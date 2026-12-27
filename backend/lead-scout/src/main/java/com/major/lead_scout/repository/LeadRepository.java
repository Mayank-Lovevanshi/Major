package com.major.lead_scout.repository;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.SearchRun;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LeadRepository extends JpaRepository<LeadRecord, Long> {
    List<LeadRecord> findByOwnerOrderByScoreDescCreatedAtDesc(AppUser owner);
    long countByOwner(AppUser owner);
    long countByOwnerAndScoreGreaterThanEqual(AppUser owner, int score);

    @EntityGraph(attributePaths = {"company", "owner", "qualifications"})
    @Query("select lead from LeadRecord lead where lower(lead.owner.email) = lower(:email) "
            + "order by lead.score desc, lead.createdAt desc")
    List<LeadRecord> findAllWithCompanyByOwnerEmail(@Param("email") String email);

    @EntityGraph(attributePaths = {"company", "owner"})
    @Query(value = """
            select lead from LeadRecord lead join lead.company company
            left join lead.qualifications qualification
            where lower(lead.owner.email) = lower(:email)
              and (qualification is null or qualification.id = (
                  select max(latest.id) from LeadQualification latest where latest.lead = lead))
              and (:query = '' or
                   lower(company.name) like lower(concat('%', :query, '%')) or
                   lower(coalesce(company.domain, '')) like lower(concat('%', :query, '%')) or
                   lower(coalesce(qualification.verifiedIndustry, company.industry, ''))
                       like lower(concat('%', :query, '%')))
              and (:category = 'ALL'
                   or (:category in ('HOT', 'WARM', 'COLD')
                       and qualification.status = 'QUALIFIED' and qualification.category = :category)
                   or (:category = 'UNCLASSIFIED'
                       and coalesce(qualification.status, 'PENDING') = 'PENDING')
                   or (:category not in ('ALL', 'HOT', 'WARM', 'COLD', 'UNCLASSIFIED')
                       and coalesce(qualification.status, 'PENDING') = :category))
            order by lead.score desc, lead.createdAt desc
            """, countQuery = """
            select count(lead) from LeadRecord lead join lead.company company
            left join lead.qualifications qualification
            where lower(lead.owner.email) = lower(:email)
              and (qualification is null or qualification.id = (
                  select max(latest.id) from LeadQualification latest where latest.lead = lead))
              and (:query = '' or
                   lower(company.name) like lower(concat('%', :query, '%')) or
                   lower(coalesce(company.domain, '')) like lower(concat('%', :query, '%')) or
                   lower(coalesce(qualification.verifiedIndustry, company.industry, ''))
                       like lower(concat('%', :query, '%')))
              and (:category = 'ALL'
                   or (:category in ('HOT', 'WARM', 'COLD')
                       and qualification.status = 'QUALIFIED' and qualification.category = :category)
                   or (:category = 'UNCLASSIFIED'
                       and coalesce(qualification.status, 'PENDING') = 'PENDING')
                   or (:category not in ('ALL', 'HOT', 'WARM', 'COLD', 'UNCLASSIFIED')
                       and coalesce(qualification.status, 'PENDING') = :category))
            """)
    Page<LeadRecord> findPageWithCompanyByOwnerEmail(@Param("email") String email,
                                                      @Param("query") String query,
                                                      @Param("category") String category,
                                                      Pageable pageable);

    @EntityGraph(attributePaths = {"company", "owner"})
    @Query("select lead from LeadRecord lead where lead.id = :id "
            + "and lower(lead.owner.email) = lower(:email)")
    Optional<LeadRecord> findOwnedWithCompanyByIdAndEmail(@Param("id") Long id,
                                                           @Param("email") String email);

    Optional<LeadRecord> findByOwnerAndCompany(AppUser owner, Company company);

    @EntityGraph(attributePaths = {"company", "owner"})
    @Query("select lead from SearchRun run join run.discoveredLeads lead "
            + "where run = :run order by lead.createdAt asc")
    List<LeadRecord> findAllBySearchRunOrderByCreatedAtAsc(@Param("run") SearchRun searchRun);
}
