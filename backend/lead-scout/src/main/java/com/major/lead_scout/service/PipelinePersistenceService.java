package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.*;
import com.major.lead_scout.entity.*;
import com.major.lead_scout.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Service
public class PipelinePersistenceService {
    private final AppUserRepository users;
    private final CompanyRepository companies;
    private final LeadRepository leads;
    private final SearchRunRepository searchRuns;
    private final RagIndexingJobRepository ragJobs;
    private final OutreachDraftRepository drafts;
    private final LeadQualificationService qualifications;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public PipelinePersistenceService(AppUserRepository users, CompanyRepository companies,
                                      LeadRepository leads, SearchRunRepository searchRuns,
                                      OutreachDraftRepository drafts, LeadQualificationService qualifications) {
        this(users, companies, leads, searchRuns, null, drafts, qualifications);
    }

    @Autowired
    public PipelinePersistenceService(AppUserRepository users, CompanyRepository companies,
                                      LeadRepository leads, SearchRunRepository searchRuns,
                                      RagIndexingJobRepository ragJobs, OutreachDraftRepository drafts,
                                      LeadQualificationService qualifications) {
        this.users = users;
        this.companies = companies;
        this.leads = leads;
        this.searchRuns = searchRuns;
        this.ragJobs = ragJobs;
        this.drafts = drafts;
        this.qualifications = qualifications;
    }

    @Transactional
    public PipelineRunResponse enqueue(String ownerEmail, SearchRequest request) {
        AppUser owner = users.findByEmailIgnoreCase(ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        SearchRun run = searchRuns.save(new SearchRun(owner, request.query(), request.industry(),
                request.location(), request.targetUrl(), writeContext(request)));
        return response(run, List.of());
    }

    @Transactional
    public Job claim(Long id) {
        if (searchRuns.claimQueuedRun(id) == 0) return null;
        SearchRun run = searchRuns.findWithOwnerById(id)
                .orElseThrow(() -> new IllegalArgumentException("Search run not found"));
        com.major.lead_scout.dto.ApiDtos.QualificationContext context = readContext(run.getQualificationContextJson());
        return new Job(run.getId(), run.getOwner().getEmail(),
                new SearchRequest(run.getCriteria(), run.getIndustry(), run.getLocation(),
                        run.getTargetUrl(), context));
    }

    @Transactional(readOnly = true)
    public List<Long> queuedRunIds() {
        return searchRuns.findTop25ByStatusOrderByCreatedAtAsc("QUEUED").stream()
                .map(SearchRun::getId)
                .toList();
    }

    @Transactional
    public void requeueInterruptedRuns() {
        searchRuns.requeueInterruptedRuns();
    }

    @Transactional
    public void updateStage(Long runId, String stage) {
        SearchRun run = getRun(runId);
        run.setStage(stage);
    }

    @Transactional
    public void setDiscoveredCount(Long runId, int count) {
        SearchRun run = getRun(runId);
        run.setDiscoveredCount(count);
    }

    @Transactional
    public SavedResult saveResult(Long runId, String title, String url,
                                 String description, String services, List<ResearchEvidence> evidence,
                                 String scrapingStatus, String scrapingError) {
        return saveResult(runId, title, url, null, null, description, services, evidence,
                scrapingStatus, scrapingError);
    }

    @Transactional
    public SavedResult saveResult(Long runId, String title, String url, String industry, String location,
                                 String description, String services, List<ResearchEvidence> evidence,
                                 String scrapingStatus, String scrapingError) {
        SearchRun run = searchRuns.findWithOwnerById(runId)
                .orElseThrow(() -> new IllegalArgumentException("Search run not found"));
        AppUser owner = users.findByIdForUpdate(run.getOwner().getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        String domain = Company.normalizeDomain(safeDomain(url));
        Company company = companies.findByOwnerAndDomainIgnoreCase(owner, domain).orElse(null);
        boolean newCompany = company == null;
        if (newCompany) company = new Company(owner, title, domain);
        company.setDomain(domain);
        company.setName(title);
        company.setSourceUrl(url);
        if (industry != null && !industry.isBlank()) company.setIndustry(industry);
        if (location != null && !location.isBlank()) company.setLocation(location);
        company.setScrapeResult(scrapingStatus, scrapingError);
        if (description != null) company.setDescription(description);
        else if (ResearchEvidence.isExtractionFailure(company.getDescription())) company.setDescription(null);
        if (services != null) company.setServices(services);
        Company savedCompany = companies.save(company);

        LeadRecord lead = leads.findByOwnerAndCompany(owner, savedCompany)
                .orElseGet(() -> {
                    LeadRecord created = new LeadRecord(owner, savedCompany, 0, "UNCLASSIFIED");
                    created.setScoringModelVersion("PENDING");
                    return created;
                });
        if (lead.getEvidence() == null || !evidence.isEmpty()) {
            String evidenceSummary = evidence.stream()
                    .map(item -> item.content() + " [Source: " + item.sourceUrl() + "]")
                    .reduce((left, right) -> left + "\n\n" + right)
                    .orElse(null);
            lead.setEvidence(evidenceSummary == null ? null
                    : evidenceSummary.substring(0, Math.min(evidenceSummary.length(), 3800)));
        }
        lead = leads.save(lead);

        if (!evidence.isEmpty() && drafts.findFirstByLeadOrderByCreatedAtDesc(lead).isEmpty()) {
            drafts.save(new OutreachDraft(lead,
                    "A focused conversation with " + savedCompany.getName(),
                    "Hello " + savedCompany.getName() + " team,\n\n"
                            + "I came across your organization while researching companies in your field. "
                            + "Would a brief conversation about whether our offering could be relevant be useful?"
                            + "\n\nBest,\nLeadScout-AI"));
        }
        run.getDiscoveredLeads().add(lead);
        run.setProcessedCount(run.getProcessedCount() + 1);
        return new SavedResult(lead, newCompany);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(Long runId, PipelineMetrics metrics) {
        SearchRun run = getRun(runId);
        run.applyMetrics(metrics);
        boolean incomplete = metrics.researchFailedCount() > 0
                || metrics.researchDisallowedCount() > 0
                || metrics.qualificationFailedCount() > 0
                || metrics.qualificationSkippedCount() > 0
                || metrics.qualificationInsufficientCount() > 0;
        String status = metrics.qualificationSuccessfulCount() == 0 ? "FAILED"
                : incomplete ? "PARTIALLY_COMPLETED" : "COMPLETED";
        run.setStatus(status);
        run.setStage(status);
        run.setErrorMessage("FAILED".equals(status)
                ? "Pipeline completed without a successful qualification."
                : incomplete ? "Pipeline completed with one or more unsuccessful stages." : null);
        if ("FAILED".equals(status)) cancelPendingRagJobs(runId);
        reconcileRagMetrics(runId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reconcileRagMetrics(Long runId) {
        if (ragJobs == null) return;
        SearchRun run = searchRuns.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalArgumentException("Search run not found"));
        List<RagIndexingJob> jobs = ragJobs.findByPipelineRunIdOrderByIdAsc(runId);
        int queued = 0;
        int running = 0;
        int successful = 0;
        int failed = 0;
        for (RagIndexingJob job : jobs) {
            switch (job.getStatus()) {
                case "PENDING" -> queued++;
                case "RUNNING" -> running++;
                case "COMPLETED" -> successful++;
                case "FAILED" -> failed++;
                default -> { }
            }
        }
        String status;
        if (running > 0) status = "RUNNING";
        else if (queued > 0) status = "PENDING";
        else if (successful + failed == 0) status = run.getRagSkippedCount() > 0 ? "SKIPPED" : "SKIPPED";
        else if (failed > 0 && successful > 0) status = "PARTIALLY_COMPLETED";
        else if (failed > 0) status = "FAILED";
        else status = "COMPLETED";
        run.applyRagMetrics(successful, failed, run.getRagSkippedCount(), queued, running, status);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long runId, String message, PipelineMetrics metrics) {
        SearchRun run = getRun(runId);
        run.applyMetrics(metrics);
        markFailed(run, message);
        cancelPendingRagJobs(runId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long runId, String message) {
        markFailed(getRun(runId), message);
        cancelPendingRagJobs(runId);
    }

    private void markFailed(SearchRun run, String message) {
        run.setStatus("FAILED");
        String safeMessage = PipelineFailureDiagnostics.safeMessage(message);
        run.setErrorMessage(safeMessage.substring(0, Math.min(safeMessage.length(), 2000)));
    }

    @Transactional(readOnly = true)
    public boolean isRunEligibleForRag(Long runId) {
        return searchRuns.findById(runId)
                .map(run -> !"FAILED".equals(run.getStatus()) && !"CANCELLED".equals(run.getStatus()))
                .orElse(false);
    }

    private void cancelPendingRagJobs(Long runId) {
        if (ragJobs == null) return;
        java.time.Instant now = java.time.Instant.now();
        for (RagIndexingJob job : ragJobs.findByPipelineRunIdOrderByIdAsc(runId)) {
            if (!"PENDING".equals(job.getStatus())) continue;
            job.setStatus("CANCELLED");
            job.setLastError("Pipeline run terminated before RAG indexing began.");
            job.setUpdatedAt(now);
        }
    }

    @Transactional(readOnly = true)
    public PipelineRunResponse status(String ownerEmail, Long runId) {
        SearchRun run = searchRuns.findByIdAndOwnerEmailIgnoreCase(runId, ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Search run not found"));
        List<LeadResponse> runLeads = leads.findAllBySearchRunOrderByCreatedAtAsc(run).stream()
                .map(this::map)
                .toList();
        return response(run, runLeads);
    }

    private SearchRun getRun(Long runId) {
        return searchRuns.findById(runId)
                .orElseThrow(() -> new IllegalArgumentException("Search run not found"));
    }

    private PipelineRunResponse response(SearchRun run, List<LeadResponse> runLeads) {
        return new PipelineRunResponse(run.getId(), run.getStatus(), run.getStage(),
                run.getDiscoveredCount(), run.getProcessedCount(), run.getErrorMessage(),
                run.getCreatedAt(), runLeads, metrics(run));
    }

    private PipelineMetricsResponse metrics(SearchRun run) {
        return new PipelineMetricsResponse(run.getExecutionDurationMs(), run.getRejectedCount(),
                run.getNewCompanyCount(), run.getReusedCompanyCount(),
                run.getResearchSuccessfulCount(), run.getResearchFailedCount(),
                run.getResearchDisallowedCount(), run.getEvidenceCollectedCount(),
                run.getQualificationSuccessfulCount(), run.getQualificationFailedCount(),
                run.getQualificationSkippedCount(), run.getQualificationInsufficientCount(),
                run.getRagSuccessfulCount(), run.getRagFailedCount(), run.getRagSkippedCount(),
                run.getRagQueuedCount(), run.getRagRunningCount(), run.getRagIndexingStatus());
    }

    private LeadResponse map(LeadRecord lead) {
        OutreachDraft draft = drafts.findFirstByLeadOrderByCreatedAtDesc(lead).orElse(null);
        OutreachResponse outreach = draft == null ? null :
                new OutreachResponse(draft.getId(), draft.getSubject(), draft.getBody(), draft.getStatus());
        Company company = lead.getCompany();
        LeadQualificationService.QualificationView qualification = qualifications.view(lead);
        return new LeadResponse(lead.getId(), company.getName(), company.getDomain(),
                qualification.verifiedIndustry(), qualification.verifiedLocation(),
                qualification.score(), qualification.category(),
                lead.getStatus(),
                ResearchEvidence.isExtractionFailure(company.getDescription()) ? null : company.getDescription(),
                ResearchEvidence.isSourceOnlyPlaceholder(lead.getEvidence()) ? null : lead.getEvidence(),
                lead.getInsights(),
                company.getSourceUrl(), company.getScrapingStatus(), company.getScrapingError(),
                company.getScrapedAt(), outreach, qualification.status(), qualification.legacyScore(),
                qualification.legacyCategory(), qualification.scoringModelVersion(),
                qualification.confidenceScore(), qualification.summary(), qualification.missingInformation(),
                qualification.breakdown(), qualification.context(), qualification.lastQualifiedAt(),
                qualification.failureReason());
    }

    private String writeContext(SearchRequest request) {
        if (request.qualificationContext() == null) return null;
        try {
            return jsonMapper.writeValueAsString(request.qualificationContext());
        } catch (Exception exception) {
            throw new IllegalStateException("Could not store qualification context", exception);
        }
    }

    private com.major.lead_scout.dto.ApiDtos.QualificationContext readContext(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return jsonMapper.readValue(json, com.major.lead_scout.dto.ApiDtos.QualificationContext.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Stored qualification context is invalid", exception);
        }
    }

    private String safeDomain(String url) {
        try {
            String host = java.net.URI.create(url).getHost();
            return host == null ? url : host;
        } catch (Exception exception) {
            return url;
        }
    }

    public record Job(Long id, String ownerEmail, SearchRequest request) {}
    public record SavedResult(LeadRecord lead, boolean newCompany) {}
}
