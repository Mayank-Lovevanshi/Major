package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.RagIndexingStatusResponse;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagIndexingJob;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.RagIndexingJobRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLTransientException;
import java.time.Instant;
import java.util.List;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.Set;

@Service
public class RagIndexingQueueService {
    private final CompanyRepository companies;
    private final RagIndexingJobRepository jobs;
    private final RagService rag;
    private final PipelinePersistenceService persistence;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final int maxAttempts;
    private final long retryBaseDelayMs;
    private final long staleRunningTimeoutMs;

    public RagIndexingQueueService(CompanyRepository companies, RagIndexingJobRepository jobs, RagService rag,
                                   @Value("${leadscout.rag.indexing.max-attempts:3}") int maxAttempts,
                                   @Value("${leadscout.rag.indexing.retry-base-delay-ms:1000}") long retryBaseDelayMs,
                                   @Value("${leadscout.rag.indexing.stale-running-timeout-ms:300000}")
                                   long staleRunningTimeoutMs) {
        this(companies, jobs, rag, null, maxAttempts, retryBaseDelayMs, staleRunningTimeoutMs);
    }

    @Autowired
    public RagIndexingQueueService(CompanyRepository companies, RagIndexingJobRepository jobs, RagService rag,
                                   PipelinePersistenceService persistence,
                                   @Value("${leadscout.rag.indexing.max-attempts:3}") int maxAttempts,
                                   @Value("${leadscout.rag.indexing.retry-base-delay-ms:1000}") long retryBaseDelayMs,
                                   @Value("${leadscout.rag.indexing.stale-running-timeout-ms:300000}")
                                   long staleRunningTimeoutMs) {
        if (maxAttempts < 1 || retryBaseDelayMs < 0 || staleRunningTimeoutMs < 1) {
            throw new IllegalArgumentException("RAG indexing retry settings are invalid.");
        }
        this.companies = companies;
        this.jobs = jobs;
        this.rag = rag;
        this.persistence = persistence;
        this.maxAttempts = maxAttempts;
        this.retryBaseDelayMs = retryBaseDelayMs;
        this.staleRunningTimeoutMs = staleRunningTimeoutMs;
    }

    @Transactional
    public boolean enqueue(Long runId, Company company, List<ResearchEvidence> evidence) {
        Company lockedCompany = companies.findByIdForUpdate(company.getId())
                .orElseThrow(() -> new IllegalArgumentException("Company not found for RAG indexing."));
        String profile = rag.embeddingProfile(lockedCompany);
        String evidenceJson = writeEvidence(evidence);
        String fingerprint = fingerprint(lockedCompany, evidence);
        RagIndexingJob job = jobs.findByCompany_IdAndEmbeddingProfile(lockedCompany.getId(), profile)
                .orElse(null);
        if (job == null) {
            jobs.save(new RagIndexingJob(lockedCompany.getOwner(), lockedCompany, runId,
                    profile, fingerprint, evidenceJson));
            return true;
        }
        if (fingerprint.equals(job.getSourceFingerprint())
                && List.of("PENDING", "RUNNING", "COMPLETED").contains(job.getStatus())) {
            job.setPipelineRunId(runId);
            job.setUpdatedAt(Instant.now());
            return false;
        }

        job.setPipelineRunId(runId);
        job.setSourceFingerprint(fingerprint);
        job.setEvidenceJson(evidenceJson);
        job.setStatus("PENDING");
        job.setAttempts(0);
        job.setLastError(null);
        job.setNextAttemptAt(Instant.now());
        job.setUpdatedAt(Instant.now());
        return true;
    }

    @Transactional(readOnly = true)
    public List<Long> pendingJobIds() {
        return jobs.findTop100ByStatusAndNextAttemptAtBeforeOrderByCreatedAtAsc("PENDING", Instant.now())
                .stream().map(RagIndexingJob::getId).toList();
    }

    @Transactional
    public int recoverStaleJobs() {
        Instant now = Instant.now();
        List<RagIndexingJob> stale = jobs.findTop100ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(
                "RUNNING", now.minusMillis(staleRunningTimeoutMs));
        Set<Long> runIds = new HashSet<>();
        for (RagIndexingJob job : stale) {
            job.setLastError("Indexing worker stopped before recording a result.");
            job.setUpdatedAt(now);
            if (job.getAttempts() < maxAttempts) {
                job.setStatus("PENDING");
                job.setNextAttemptAt(now);
            } else {
                job.setStatus("FAILED");
            }
            if (job.getPipelineRunId() != null) runIds.add(job.getPipelineRunId());
        }
        reconcile(runIds);
        return stale.size();
    }

    @Transactional
    public int recoverInterruptedJobs() {
        Instant now = Instant.now();
        List<RagIndexingJob> interrupted =
                jobs.findTop100ByStatusOrderByUpdatedAtAsc("RUNNING");
        Set<Long> runIds = new HashSet<>();
        for (RagIndexingJob job : interrupted) {
            job.setLastError("Indexing interrupted by application restart.");
            job.setUpdatedAt(now);
            if (job.getAttempts() < maxAttempts) {
                job.setStatus("PENDING");
                job.setNextAttemptAt(now);
            } else {
                job.setStatus("FAILED");
            }
            if (job.getPipelineRunId() != null) runIds.add(job.getPipelineRunId());
        }
        reconcile(runIds);
        return interrupted.size();
    }

    @Transactional
    public ClaimedJob claim(Long jobId) {
        RagIndexingJob job = jobs.findByIdForUpdate(jobId).orElse(null);
        if (job == null || !"PENDING".equals(job.getStatus())
                || job.getNextAttemptAt().isAfter(Instant.now())) return null;
        if (job.getPipelineRunId() != null && persistence != null
                && !persistence.isRunEligibleForRag(job.getPipelineRunId())) {
            job.setStatus("CANCELLED");
            job.setLastError("Pipeline run terminated before RAG indexing began.");
            job.setUpdatedAt(Instant.now());
            return null;
        }
        Company company = companies.findWithOwnerById(job.getCompany().getId())
                .orElseThrow(() -> new IllegalArgumentException("Company not found for RAG indexing."));
        job.setStatus("RUNNING");
        job.setAttempts(job.getAttempts() + 1);
        job.setUpdatedAt(Instant.now());
        return new ClaimedJob(job.getId(), job.getPipelineRunId(), company,
                readEvidence(job.getEvidenceJson()), job.getAttempts());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(Long jobId) {
        RagIndexingJob job = jobs.findByIdForUpdate(jobId)
                .orElseThrow(() -> new IllegalArgumentException("RAG indexing job not found."));
        if ("COMPLETED".equals(job.getStatus())) return;
        if (!List.of("PENDING", "RUNNING").contains(job.getStatus())) return;
        job.setStatus("COMPLETED");
        job.setLastError(null);
        job.setUpdatedAt(Instant.now());
        if (persistence != null && job.getPipelineRunId() != null) {
            persistence.reconcileRagMetrics(job.getPipelineRunId());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long jobId, RuntimeException failure) {
        RagIndexingJob job = jobs.findByIdForUpdate(jobId)
                .orElseThrow(() -> new IllegalArgumentException("RAG indexing job not found."));
        if ("COMPLETED".equals(job.getStatus()) || "FAILED".equals(job.getStatus())) return;
        if (!"RUNNING".equals(job.getStatus()) && !"PENDING".equals(job.getStatus())) return;
        String message = PipelineFailureDiagnostics.safeMessage(failure);
        job.setLastError(message.substring(0, Math.min(message.length(), 1000)));
        job.setUpdatedAt(Instant.now());
        if (retryable(failure) && job.getAttempts() < maxAttempts) {
            long delay = Math.min(retryBaseDelayMs * (1L << Math.min(job.getAttempts() - 1, 10)), 60_000);
            job.setStatus("PENDING");
            job.setNextAttemptAt(Instant.now().plusMillis(delay));
        } else {
            job.setStatus("FAILED");
        }
        if (persistence != null && job.getPipelineRunId() != null) {
            persistence.reconcileRagMetrics(job.getPipelineRunId());
        }
    }

    private void reconcile(Set<Long> runIds) {
        if (persistence == null) return;
        for (Long runId : runIds) persistence.reconcileRagMetrics(runId);
    }

    @Transactional(readOnly = true)
    public List<RagIndexingStatusResponse> listForOwner(String ownerEmail) {
        return jobs.findTop100ByOwner_EmailIgnoreCaseOrderByUpdatedAtDesc(ownerEmail).stream()
                .map(job -> new RagIndexingStatusResponse(job.getId(), job.getPipelineRunId(),
                        job.getCompany().getId(), job.getCompany().getDomain(), job.getStatus(),
                        job.getAttempts(), job.getLastError(), job.getCreatedAt(), job.getUpdatedAt()))
                .toList();
    }

    private boolean retryable(RuntimeException failure) {
        if (failure instanceof DataAccessResourceFailureException) return true;
        Integer status = PipelineFailureDiagnostics.httpStatus(failure);
        if (status != null) return status == 408 || status == 429 || status >= 500;
        String state = PipelineFailureDiagnostics.sqlState(failure);
        if ("40001".equals(state) || "40P01".equals(state) || "HYT00".equals(state)) return true;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLTransientException
                    || cause instanceof java.net.SocketTimeoutException
                    || cause.getClass().getSimpleName().contains("Timeout")) return true;
        }
        return false;
    }

    private String writeEvidence(List<ResearchEvidence> evidence) {
        try {
            return jsonMapper.writeValueAsString(evidence == null ? List.of() : evidence);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not store RAG indexing evidence.", exception);
        }
    }

    private List<ResearchEvidence> readEvidence(String json) {
        try {
            return jsonMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception exception) {
            throw new IllegalStateException("Stored RAG indexing evidence is invalid.", exception);
        }
    }

    private String fingerprint(Company company, List<ResearchEvidence> evidence) {
        String stableEvidence = evidence == null ? "" : evidence.stream()
                .map(item -> String.join("|", nullToEmpty(item.id()), nullToEmpty(item.sourceUrl()),
                        nullToEmpty(item.sourceType()), nullToEmpty(item.content())))
                .sorted()
                .reduce("", (left, right) -> left + "\n" + right);
        return sha256(String.join("\n",
                nullToEmpty(company.getDescription()), nullToEmpty(company.getServices()),
                nullToEmpty(company.getSourceUrl()), nullToEmpty(company.getScrapingStatus()), stableEvidence));
    }

    private String sha256(String input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not hash RAG indexing source.", exception);
        }
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public record ClaimedJob(Long id, Long pipelineRunId, Company company,
                             List<ResearchEvidence> evidence, int attempt) {}
}
