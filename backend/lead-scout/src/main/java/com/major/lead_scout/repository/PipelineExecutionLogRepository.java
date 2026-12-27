package com.major.lead_scout.repository;

import com.major.lead_scout.entity.PipelineExecutionLog;
import com.major.lead_scout.entity.PipelineLogLevel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PipelineExecutionLogRepository extends JpaRepository<PipelineExecutionLog, Long> {
    Page<PipelineExecutionLog> findByRunIdOrderByCreatedAtDescIdDesc(Long runId, Pageable pageable);

    Page<PipelineExecutionLog> findByRunIdAndLevelOrderByCreatedAtDescIdDesc(
            Long runId, PipelineLogLevel level, Pageable pageable);

    @Query("select distinct log.runId, log.companyId from PipelineExecutionLog log "
            + "where log.runId in :runIds and log.companyId is not null and log.level in :levels")
    List<Object[]> findCompanyIssues(@Param("runIds") Collection<Long> runIds,
                                     @Param("levels") Collection<PipelineLogLevel> levels);
}
