package com.major.lead_scout.repository;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import jakarta.persistence.LockModeType;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    Optional<Company> findByOwnerAndDomainIgnoreCase(AppUser owner, String domain);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select company from Company company where company.id = :id")
    Optional<Company> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "owner")
    @Query("select company from Company company where company.id = :id")
    Optional<Company> findWithOwnerById(@Param("id") Long id);
}
