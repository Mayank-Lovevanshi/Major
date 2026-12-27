package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.PipelineExecutionLogResponse;
import com.major.lead_scout.dto.ApiDtos.PipelineRunSummaryResponse;
import com.major.lead_scout.entity.*;
import com.major.lead_scout.repository.PipelineExecutionLogRepository;
import com.major.lead_scout.repository.SearchRunRepository;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PipelineLoggingService {
    private static final List<PipelineLogLevel> FAILURE_LEVELS =
            List.of(PipelineLogLevel.WARN, PipelineLogLevel.ERROR);

    private final PipelineExecutionLogRepository logs;
    private final SearchRunRepository searchRuns;

    public PipelineLoggingService(PipelineExecutionLogRepository logs, SearchRunRepository searchRuns) {
        this.logs = logs;
        this.searchRuns = searchRuns;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long companyId, PipelineStage stage, PipelineLogLevel level,
                       String message, Long durationMs) {
        String runId = MDC.get("runId");
        if (runId == null || runId.isBlank()) {
            throw new IllegalStateException("Pipeline execution log requires a runId in MDC.");
        }
        logs.save(new PipelineExecutionLog(Long.valueOf(runId), companyId, stage,
                level, message, durationMs));
    }

    @Transactional(readOnly = true)
    public List<PipelineRunSummaryResponse> listRuns(String ownerEmail) {
        List<SearchRun> runs = searchRuns.findTop25ByOwnerEmailIgnoreCaseOrderByCreatedAtDesc(ownerEmail);
        if (runs.isEmpty()) return List.of();

        List<Long> runIds = runs.stream().map(SearchRun::getId).toList();
        Map<Long, Set<Long>> issueCompanies = issueCompanies(runIds);
        return runs.stream().map(run -> summary(run,
                issueCompanies.getOrDefault(run.getId(), Set.of()).size())).toList();
    }

    @Transactional(readOnly = true)
    public List<PipelineExecutionLogResponse> getLogs(String ownerEmail, Long runId,
                                                       PipelineLogLevel level, int requestedLimit) {
        ownedRun(ownerEmail, runId);
        int limit = Math.max(1, Math.min(requestedLimit, 250));
        PageRequest pageRequest = PageRequest.of(0, limit);
        Page<PipelineExecutionLog> page = level == null
                ? logs.findByRunIdOrderByCreatedAtDescIdDesc(runId, pageRequest)
                : logs.findByRunIdAndLevelOrderByCreatedAtDescIdDesc(runId, level, pageRequest);
        List<PipelineExecutionLogResponse> result = new ArrayList<>(page.getContent().stream()
                .map(this::response)
                .toList());
        java.util.Collections.reverse(result);
        return List.copyOf(result);
    }

    private SearchRun ownedRun(String ownerEmail, Long runId) {
        return searchRuns.findByIdAndOwnerEmailIgnoreCase(runId, ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Pipeline run not found."));
    }

    private Map<Long, Set<Long>> issueCompanies(Collection<Long> runIds) {
        Map<Long, Set<Long>> result = new HashMap<>();
        for (Object[] row : logs.findCompanyIssues(runIds, FAILURE_LEVELS)) {
            Long runId = ((Number) row[0]).longValue();
            Long companyId = ((Number) row[1]).longValue();
            result.computeIfAbsent(runId, ignored -> new HashSet<>()).add(companyId);
        }
        return result;
    }

    private PipelineRunSummaryResponse summary(SearchRun run, int issueCount) {
        int failedCount = Math.min(run.getDiscoveredCount(), issueCount);
        if ("FAILED".equals(run.getStatus())) {
            failedCount = Math.min(run.getDiscoveredCount(),
                    Math.max(failedCount, run.getDiscoveredCount() - run.getProcessedCount()));
        }
        int successfulCount = run.getQualificationSuccessfulCount() > 0
                ? run.getQualificationSuccessfulCount()
                : Math.max(0, run.getProcessedCount() - issueCount);
        return new PipelineRunSummaryResponse(run.getId(), run.getStatus(), run.getStage(),
                run.getDiscoveredCount(), run.getProcessedCount(), successfulCount, failedCount,
                run.getErrorMessage(), run.getCreatedAt(), metrics(run));
    }

    private com.major.lead_scout.dto.ApiDtos.PipelineMetricsResponse metrics(SearchRun run) {
        return new com.major.lead_scout.dto.ApiDtos.PipelineMetricsResponse(
                run.getExecutionDurationMs(), run.getRejectedCount(), run.getNewCompanyCount(),
                run.getReusedCompanyCount(), run.getResearchSuccessfulCount(),
                run.getResearchFailedCount(), run.getResearchDisallowedCount(),
                run.getEvidenceCollectedCount(), run.getQualificationSuccessfulCount(),
                run.getQualificationFailedCount(), run.getQualificationSkippedCount(),
                run.getQualificationInsufficientCount(), run.getRagSuccessfulCount(),
                run.getRagFailedCount(), run.getRagSkippedCount(), run.getRagQueuedCount(),
                run.getRagRunningCount(), run.getRagIndexingStatus());
    }

    private PipelineExecutionLogResponse response(PipelineExecutionLog log) {
        return new PipelineExecutionLogResponse(log.getId(), log.getRunId(), log.getCompanyId(),
                log.getStage().name(), log.getLevel().name(), log.getMessage(),
                log.getDurationMs(), log.getCreatedAt());
    }
}
