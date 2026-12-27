package com.major.lead_scout.repository;

import com.major.lead_scout.entity.LeadQualification;
import com.major.lead_scout.entity.LeadRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LeadQualificationRepository extends JpaRepository<LeadQualification, Long> {
    Optional<LeadQualification> findFirstByLeadOrderByCreatedAtDescIdDesc(LeadRecord lead);
    Optional<LeadQualification> findFirstByLeadAndStatusOrderByCompletedAtDescIdDesc(LeadRecord lead, String status);
}
