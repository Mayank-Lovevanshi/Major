package com.major.lead_scout.repository;

import com.major.lead_scout.entity.AiAgentResult;
import com.major.lead_scout.entity.LeadRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface AiAgentResultRepository extends JpaRepository<AiAgentResult, Long> {
    Optional<AiAgentResult> findFirstByLeadAndResultTypeOrderByVersionDesc(LeadRecord lead, String resultType);
    List<AiAgentResult> findByLeadAndResultTypeOrderByVersionDesc(LeadRecord lead, String resultType);
}
