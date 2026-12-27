package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.PipelineRunResponse;
import com.major.lead_scout.dto.ApiDtos.LeadResponse;
import com.major.lead_scout.dto.ApiDtos.OutreachResponse;
import com.major.lead_scout.dto.ApiDtos.SearchRequest;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.OutreachDraft;
import com.major.lead_scout.entity.PipelineMetrics;
import com.major.lead_scout.entity.PipelineLogLevel;
import com.major.lead_scout.entity.PipelineStage;
import com.major.lead_scout.entity.LeadQualification;
import com.major.lead_scout.repository.OutreachDraftRepository;
import org.jsoup.nodes.Document;
import org.slf4j.MDC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;

@Service
public class PipelineService {
    private static final Logger logger = LoggerFactory.getLogger(PipelineService.class);

    private final PipelinePersistenceService persistence;
    private final CompanyDiscoveryService companyDiscovery;
    private final RagService ragService;
    private final RagIndexingQueueService ragIndexingQueue;
    private final LeadQualificationService qualificationService;
    private final PipelineLoggingService pipelineLogging;
    private final OutreachDraftRepository drafts;
    private final WebsiteScraperService websiteScraper;
    private final ThreadPoolExecutor companyWorkExecutor;

    public PipelineService(PipelinePersistenceService persistence,
                           CompanyDiscoveryService companyDiscovery,
                           RagService ragService,
                           RagIndexingQueueService ragIndexingQueue,
                           LeadQualificationService qualificationService,
                           PipelineLoggingService pipelineLogging,
                           OutreachDraftRepository drafts,
                           WebsiteScraperService websiteScraper,
                           @Qualifier("companyWorkExecutor") ThreadPoolExecutor companyWorkExecutor) {
        this.persistence = persistence;
        this.companyDiscovery = companyDiscovery;
        this.ragService = ragService;
        this.ragIndexingQueue = ragIndexingQueue;
        this.qualificationService = qualificationService;
        this.pipelineLogging = pipelineLogging;
        this.drafts = drafts;
        this.websiteScraper = websiteScraper;
        this.companyWorkExecutor = companyWorkExecutor;
    }

    public PipelineRunResponse submit(Authentication authentication, SearchRequest request) {
        PipelineRunResponse run = persistence.enqueue(authentication.getName(), request);
        String previousRunId = MDC.get("runId");
        MDC.put("runId", run.runId().toString());
        try {
            logger.atInfo()
                    .addKeyValue("event", "pipeline.initiated")
                    .addKeyValue("status", run.status())
                    .log("Pipeline execution initiated");
            recordLog(null, PipelineStage.INITIALIZATION, PipelineLogLevel.INFO,
                    "Pipeline initiated", null);
        } finally {
            if (previousRunId == null) MDC.remove("runId");
            else MDC.put("runId", previousRunId);
        }
        return run;
    }

    public PipelineRunResponse status(String ownerEmail, Long runId) {
        return persistence.status(ownerEmail, runId);
    }

    public LeadResponse map(LeadRecord lead) {
        OutreachDraft draft = drafts.findFirstByLeadOrderByCreatedAtDesc(lead).orElse(null);
        OutreachResponse outreach = draft == null ? null :
                new OutreachResponse(draft.getId(), draft.getSubject(), draft.getBody(), draft.getStatus());
        Company company = lead.getCompany();
        LeadQualificationService.QualificationView qualification = qualificationService.view(lead);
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

    public ResearchSnapshot researchForLead(String sourceUrl) {
        ResearchProfile profile = research(new DiscoveryResult(readName(sourceUrl), sourceUrl, null,
                null, null, null, null));
        return new ResearchSnapshot(profile.evidence(), profile.failureReason(),
                profile.scrapingStatus(), profile.scrapingError());
    }

    public void process(Long runId) {
        PipelinePersistenceService.Job job = persistence.claim(runId);
        if (job == null) return;

        String previousRunId = MDC.get("runId");
        MDC.put("runId", runId.toString());
        long pipelineStartedAt = System.nanoTime();
        PipelineCounters counters = new PipelineCounters();
        try {
            logger.atInfo()
                    .addKeyValue("event", "pipeline.started")
                    .addKeyValue("status", "RUNNING")
                    .log("Pipeline execution started");
            recordLog(null, PipelineStage.INITIALIZATION, PipelineLogLevel.INFO,
                    "Pipeline started", null);
            persistence.updateStage(runId, "DISCOVERY");
            DiscoveryBatch discovery = executeStage("company_discovery", null,
                    () -> discover(job.request()));
            List<DiscoveryResult> discovered = discovery.accepted();
            counters.rejectedCount = discovery.rejectedCount();
            persistence.setDiscoveredCount(runId, discovery.candidateCount());
            logger.atInfo()
                    .addKeyValue("event", "pipeline.discovery.results")
                    .addKeyValue("resultCount", discovery.candidateCount())
                    .addKeyValue("rejectedCount", discovery.rejectedCount())
                    .log("Company discovery results recorded");
            recordLog(null, PipelineStage.DISCOVERY, PipelineLogLevel.INFO,
                    "Discovery completed; candidates=" + discovery.candidateCount()
                            + "; rejected=" + discovery.rejectedCount()
                            + "; accepted=" + discovered.size(), null);

            List<CompletableFuture<ResearchProfile>> researchTasks = discovered.stream()
                    .map(result -> companyWorkExecutor == null
                            ? CompletableFuture.completedFuture(research(result))
                            : CompletableFuture.supplyAsync(() -> research(result), companyWorkExecutor))
                    .toList();
            List<QualificationTask> qualificationTasks = new ArrayList<>();
            List<RagIndexRequest> processedCompanies = new ArrayList<>();
            List<RagIndexRequest> ragEligibleCompanies = new ArrayList<>();
            for (int index = 0; index < discovered.size(); index++) {
                DiscoveryResult result = discovered.get(index);
                persistence.updateStage(runId, "RESEARCH");
                ResearchProfile profile = researchTasks.get(index).join();
                persistence.updateStage(runId, "SCORING");
                PipelinePersistenceService.SavedResult saved = persistence.saveResult(runId, result.title(),
                        result.url(), result.industry(), result.location(),
                        profile.description(), profile.services(), profile.evidence(),
                        profile.scrapingStatus(), profile.scrapingError());
                LeadRecord lead = saved.lead();
                if (saved.newCompany()) counters.newCompanyCount++;
                else counters.reusedCompanyCount++;
                counters.evidenceCollectedCount += profile.evidence().size();
                if ("SUCCESS".equals(profile.scrapingStatus())) counters.researchSuccessfulCount++;
                else if ("DISALLOWED".equals(profile.scrapingStatus())) counters.researchDisallowedCount++;
                else counters.researchFailedCount++;
                String domain = lead.getCompany().getDomain();
                Long companyId = lead.getCompany().getId();
                if (profile.failureReason() != null || !"SUCCESS".equals(profile.scrapingStatus())) {
                    recordLog(companyId, PipelineStage.EXTRACTION, PipelineLogLevel.WARN,
                            "Website extraction or evidence collection was incomplete", null);
                    if (index < discovered.size() - 1) {
                        recordLog(companyId, PipelineStage.RESEARCH, PipelineLogLevel.INFO,
                                "Continuing with remaining companies", null);
                    }
                }
                long qualificationStartedAt = logStageStarted("lead_qualification", domain, companyId);
                String pipelineId = runId.toString();
                CompletableFuture<LeadQualification> qualificationFuture =
                        companyWorkExecutor == null
                                ? CompletableFuture.completedFuture(qualificationService.qualify(
                                lead, job.request().qualificationContext(), profile.evidence(),
                                profile.failureReason(), pipelineId))
                                : CompletableFuture.supplyAsync(() -> qualificationService.qualify(
                                lead, job.request().qualificationContext(), profile.evidence(),
                                profile.failureReason(), pipelineId),
                                        companyWorkExecutor);
                qualificationTasks.add(new QualificationTask(domain, companyId, qualificationStartedAt,
                        qualificationFuture));
                RagIndexRequest ragRequest = new RagIndexRequest(lead.getCompany(), profile.evidence());
                processedCompanies.add(ragRequest);
                List<ResearchEvidence> websiteEvidence =
                        ragEvidenceForOfficialSite(result.url(), profile.evidence());
                if ("SUCCESS".equals(profile.scrapingStatus()) && !websiteEvidence.isEmpty()) {
                    ragEligibleCompanies.add(new RagIndexRequest(lead.getCompany(), websiteEvidence));
                }
            }
            for (QualificationTask task : qualificationTasks) {
                LeadQualification qualification = task.future().join();
                switch (qualification.getStatus()) {
                    case "QUALIFIED" -> counters.qualificationSuccessfulCount++;
                    case "FAILED" -> counters.qualificationFailedCount++;
                    case "INSUFFICIENT_DATA" -> counters.qualificationInsufficientCount++;
                    default -> counters.qualificationSkippedCount++;
                }
                PipelineLogLevel qualificationLevel = "FAILED".equals(qualification.getStatus())
                        ? PipelineLogLevel.ERROR
                        : "INSUFFICIENT_DATA".equals(qualification.getStatus())
                        ? PipelineLogLevel.WARN : PipelineLogLevel.INFO;
                String qualificationMessage = "Lead qualification " + qualification.getStatus()
                        + (qualification.getScore() == null ? ""
                        : "; score=" + qualification.getScore() + "; category=" + qualification.getCategory())
                        + (qualification.getFailureReason() == null ? ""
                        : "; reason=" + PipelineFailureDiagnostics.safeMessage(qualification.getFailureReason()));
                logStageCompleted("lead_qualification", task.domain(), task.companyId(), task.startedAt,
                        qualificationMessage, qualificationLevel);
            }

            if (ragService.isEnabled()) {
                persistence.updateStage(runId, "RAG_INDEXING");
                counters.ragSkippedCount += processedCompanies.size() - ragEligibleCompanies.size();
                for (RagIndexRequest request : ragEligibleCompanies) {
                    try {
                        boolean queued = executeStage("rag_indexing", request.company().getDomain(),
                                request.company().getId(), () -> ragIndexingQueue.enqueue(
                                        runId, request.company(), request.evidence()));
                        if (queued) counters.ragQueuedCount++;
                    } catch (RuntimeException exception) {
                        counters.ragFailedCount++;
                        logger.atError()
                                .addKeyValue("event", "pipeline.rag_indexing.failed")
                                .addKeyValue("runId", runId)
                                .addKeyValue("companyId", request.company().getId())
                                .addKeyValue("companyDomain", request.company().getDomain())
                                .addKeyValue("failureReason", PipelineFailureDiagnostics.safeMessage(exception))
                                .log("RAG indexing failed; pipeline continues");
                    }
                }
            } else {
                counters.ragSkippedCount += processedCompanies.size();
                logger.atInfo().addKeyValue("event", "pipeline.stage.skipped")
                        .addKeyValue("stage", "rag_indexing")
                        .addKeyValue("reason", "disabled").log("Pipeline stage skipped");
                recordLog(null, PipelineStage.RAG_INDEXING, PipelineLogLevel.INFO,
                        "RAG indexing skipped; disabled", null);
            }
            if (ragService.isEnabled() && ragEligibleCompanies.isEmpty()) {
                logger.atInfo().addKeyValue("event", "pipeline.stage.skipped")
                        .addKeyValue("stage", "rag_indexing")
                        .addKeyValue("reason", "no_companies").log("Pipeline stage skipped");
                recordLog(null, PipelineStage.RAG_INDEXING, PipelineLogLevel.INFO,
                        "RAG indexing skipped; no companies", null);
            }
            long durationMs = elapsedMillis(pipelineStartedAt);
            PipelineMetrics metrics = counters.snapshot(durationMs);
            String terminalStatus = terminalStatus(metrics);
            persistence.complete(runId, metrics);
            logger.atInfo()
                    .addKeyValue("event", "pipeline.completed")
                    .addKeyValue("status", terminalStatus)
                    .addKeyValue("discoveredCount", discovery.candidateCount())
                    .addKeyValue("rejectedCount", counters.rejectedCount)
                    .addKeyValue("processedCount", processedCompanies.size())
                    .addKeyValue("qualifiedCount", counters.qualificationSuccessfulCount)
                    .addKeyValue("qualificationFailedCount", counters.qualificationFailedCount)
                    .addKeyValue("qualificationInsufficientCount", counters.qualificationInsufficientCount)
                    .addKeyValue("ragFailedCount", counters.ragFailedCount)
                    .addKeyValue("ragQueuedCount", counters.ragQueuedCount)
                    .addKeyValue("durationMs", durationMs)
                    .log("Pipeline execution completed");
            PipelineLogLevel finalLevel = "COMPLETED".equals(terminalStatus)
                    ? PipelineLogLevel.INFO : "FAILED".equals(terminalStatus)
                    ? PipelineLogLevel.ERROR : PipelineLogLevel.WARN;
            recordLog(null, PipelineStage.COMPLETION, finalLevel,
                    "Pipeline " + terminalStatus + "; durationMs=" + durationMs
                            + "; discovered=" + discovery.candidateCount()
                            + "; rejected=" + counters.rejectedCount
                            + "; processed=" + processedCompanies.size()
                            + "; newCompanies=" + counters.newCompanyCount
                            + "; reusedCompanies=" + counters.reusedCompanyCount
                            + "; researchSuccess=" + counters.researchSuccessfulCount
                            + "; researchFailed=" + counters.researchFailedCount
                            + "; researchDisallowed=" + counters.researchDisallowedCount
                            + "; evidence=" + counters.evidenceCollectedCount
                            + "; qualificationSuccess=" + counters.qualificationSuccessfulCount
                            + "; qualificationFailed=" + counters.qualificationFailedCount
                            + "; qualificationSkipped=" + counters.qualificationSkippedCount
                            + "; qualificationInsufficient=" + counters.qualificationInsufficientCount
                            + "; ragSuccess=" + counters.ragSuccessfulCount
                            + "; ragFailed=" + counters.ragFailedCount
                            + "; ragSkipped=" + counters.ragSkippedCount
                            + "; ragQueued=" + counters.ragQueuedCount,
                    durationMs);
        } catch (RuntimeException exception) {
            logger.atError()
                    .addKeyValue("event", "pipeline.failed")
                    .addKeyValue("durationMs", elapsedMillis(pipelineStartedAt))
                    .addKeyValue("errorType", exception.getClass().getSimpleName())
                    .addKeyValue("runId", runId)
                    .addKeyValue("failureReason", PipelineFailureDiagnostics.safeMessage(exception))
                    .setCause(exception)
                    .log("Pipeline execution failed");
            try {
                recordLog(null, PipelineStage.COMPLETION, PipelineLogLevel.ERROR,
                        "Pipeline failed; " + PipelineFailureDiagnostics.safeMessage(exception),
                        elapsedMillis(pipelineStartedAt));
            } finally {
                persistence.fail(runId, PipelineFailureDiagnostics.safeMessage(exception),
                        counters.snapshot(elapsedMillis(pipelineStartedAt)));
            }
        } finally {
            if (previousRunId == null) MDC.remove("runId");
            else MDC.put("runId", previousRunId);
        }
    }

    private DiscoveryBatch discover(SearchRequest request) {
        CompanyDiscoveryService.DiscoveryBatch batch = companyDiscovery.discover(request.query(),
                request.industry(), request.location(), request.targetUrl());
        List<DiscoveryResult> results = batch.accepted().stream()
                .map(company -> new DiscoveryResult(company.name(), company.websiteUrl(),
                        company.evidence(), company.sourceUrl(), company.industry(), company.location(),
                        company.verifiedPage()))
                .toList();
        return new DiscoveryBatch(results, batch.sourceCount(), batch.rejectedCount());
    }

    private ResearchProfile research(DiscoveryResult source) {
        List<ResearchEvidence> evidence = new ArrayList<>();
        if (source.snippet() != null && !source.snippet().isBlank()) {
            evidence.add(new ResearchEvidence("search-1", source.snippet(),
                    source.sourceUrl() == null ? source.url() : source.sourceUrl(),
                    "SEARCH_RESULT", java.time.Instant.now().toString()));
        }
        String domain = safeDomain(source.url());
        long researchStartedAt = logStageStarted("website_research", domain);
        WebsiteScraperService.ScrapeResult scrape = source.verifiedPage() == null
                ? websiteScraper.scrape(source.url()) : source.verifiedPage();
        String scrapeError = scrape.error() == null ? null
                : (scrape.failureCategory() == null ? "" : scrape.failureCategory() + ": ")
                + scrape.error();
        logStageCompleted("website_research", domain, null, researchStartedAt,
                "Website research completed; status=" + scrape.status()
                        + (scrape.failureCategory() == null ? "" : "; failureCategory=" + scrape.failureCategory()),
                scrape.succeeded() ? PipelineLogLevel.INFO : PipelineLogLevel.WARN);
        if (!scrape.succeeded()) {
            logger.atWarn()
                    .addKeyValue("event", "pipeline.website_research.failed")
                    .addKeyValue("companyDomain", domain)
                    .addKeyValue("scrapeStatus", scrape.status())
                    .addKeyValue("failureReason", scrape.error())
                    .log("Website research failed");
            logger.atInfo().addKeyValue("event", "pipeline.stage.skipped")
                    .addKeyValue("stage", "evidence_extraction")
                    .addKeyValue("companyDomain", domain).addKeyValue("reason", "website_research_failed")
                    .log("Pipeline stage skipped");
            recordLog(null, PipelineStage.EXTRACTION, PipelineLogLevel.WARN,
                    "Evidence extraction skipped after website research failure", null);
            return new ResearchProfile(null, null, evidence,
                    "Website extraction failed: " + scrapeError, scrape.status(), scrapeError);
        }
        long extractionStartedAt = logStageStarted("evidence_extraction", domain);
        try {
            Document document = scrape.document();
            String description = document.select("meta[name=description]").attr("content");
            if (description.isBlank()) {
                description = document.select("main p, article p").stream()
                        .map(element -> element.text())
                        .filter(text -> !text.isBlank())
                        .findFirst().orElse(null);
            }
            description = description == null || description.isBlank() ? null
                    : description.substring(0, Math.min(description.length(), 4000));
            String services = document.select("h1,h2,h3").stream()
                    .map(element -> element.text())
                    .filter(text -> !text.isBlank())
                    .distinct()
                    .limit(12)
                    .reduce((left, right) -> left + " | " + right)
                    .orElse(null);
            if (services != null && services.length() > 4000) services = services.substring(0, 4000);
            String pageEvidence = document.select("meta[name=description]").attr("content") + "\n"
                    + document.select("main p, article p, main li, article li").stream()
                    .map(element -> element.text())
                    .filter(text -> !text.isBlank())
                    .limit(20)
                    .reduce((left, right) -> left + "\n" + right)
                    .orElse("");
            if (pageEvidence.isBlank()) pageEvidence = services == null ? "" : services;
            if (!pageEvidence.isBlank()) {
                evidence.add(new ResearchEvidence("website-1",
                        pageEvidence.substring(0, Math.min(pageEvidence.length(), 6000)),
                        source.url(), "WEBSITE", java.time.Instant.now().toString()));
            }
            String failure = evidence.isEmpty()
                    ? "Website returned no usable company information."
                    : null;
            logStageCompleted("evidence_extraction", domain, null, extractionStartedAt,
                    "Website evidence extraction completed; evidenceCount=" + evidence.size(),
                    failure == null ? PipelineLogLevel.INFO : PipelineLogLevel.WARN);
            return new ResearchProfile(description, services, evidence, failure,
                    scrape.status(), null);
        } catch (Exception exception) {
            logger.atError()
                    .addKeyValue("event", "pipeline.stage.failed")
                    .addKeyValue("stage", "evidence_extraction")
                    .addKeyValue("companyDomain", domain)
                    .addKeyValue("durationMs", elapsedMillis(extractionStartedAt))
                    .addKeyValue("errorType", exception.getClass().getSimpleName())
                    .setCause(exception)
                    .log("Pipeline stage failed");
            recordLog(null, PipelineStage.EXTRACTION, PipelineLogLevel.ERROR,
                    "Evidence extraction failed; errorType=" + exception.getClass().getSimpleName(),
                    elapsedMillis(extractionStartedAt));
            return new ResearchProfile(null, null, evidence,
                    "Website extraction failed: " + exception.getClass().getSimpleName(),
                    "FAILED", exception.getClass().getSimpleName());
        }
    }

    private <T> T executeStage(String stage, String companyDomain, Supplier<T> action) {
        return executeStage(stage, companyDomain, null, action);
    }

    private <T> T executeStage(String stage, String companyDomain, Long companyId, Supplier<T> action) {
        long startedAt = logStageStarted(stage, companyDomain, companyId);
        try {
            T result = action.get();
            String completion = stage.equals("rag_indexing")
                    ? Boolean.FALSE.equals(result) ? "RAG indexing request deduplicated"
                    : "RAG indexing request queued"
                    : stageLabel(stage) + " completed";
            logStageCompleted(stage, companyDomain, companyId, startedAt, completion, PipelineLogLevel.INFO);
            return result;
        } catch (RuntimeException exception) {
            var event = logger.atError()
                    .addKeyValue("event", "pipeline.stage.failed")
                    .addKeyValue("stage", stage)
                    .addKeyValue("companyDomain", companyDomain)
                    .addKeyValue("companyId", companyId)
                    .addKeyValue("runId", MDC.get("runId"))
                    .addKeyValue("durationMs", elapsedMillis(startedAt))
                    .addKeyValue("errorType", exception.getClass().getSimpleName())
                    .addKeyValue("failureReason", PipelineFailureDiagnostics.safeMessage(exception))
                    .addKeyValue("sqlState", PipelineFailureDiagnostics.sqlState(exception))
                    .addKeyValue("constraintName", PipelineFailureDiagnostics.constraintName(exception));
            if ("rag_indexing".equals(stage)) {
                event.setCause(exception).log("Best-effort pipeline stage failed");
            } else {
                event.setCause(exception).log("Pipeline stage failed");
            }
            recordLog(companyId, pipelineStage(stage), PipelineLogLevel.ERROR,
                    stageLabel(stage) + " failed; " + PipelineFailureDiagnostics.safeMessage(exception),
                    elapsedMillis(startedAt));
            throw exception;
        }
    }

    private long logStageStarted(String stage, String companyDomain) {
        return logStageStarted(stage, companyDomain, null);
    }

    private long logStageStarted(String stage, String companyDomain, Long companyId) {
        long startedAt = System.nanoTime();
        var event = logger.atInfo()
                .addKeyValue("event", "pipeline.stage.started")
                .addKeyValue("stage", stage);
        if (companyDomain != null) event.addKeyValue("companyDomain", companyDomain);
        event.log("Pipeline stage started");
        recordLog(companyId, pipelineStage(stage), PipelineLogLevel.INFO,
                stageLabel(stage) + " started"
                        + (companyDomain == null ? "" : "; companyDomain=" + companyDomain), null);
        return startedAt;
    }

    private void logStageCompleted(String stage, String companyDomain, Long companyId, long startedAt,
                                   String message, PipelineLogLevel level) {
        var event = switch (level) {
            case WARN -> logger.atWarn();
            case ERROR -> logger.atError();
            default -> logger.atInfo();
        };
        event
                .addKeyValue("event", "pipeline.stage.completed")
                .addKeyValue("stage", stage)
                .addKeyValue("durationMs", elapsedMillis(startedAt));
        if (companyDomain != null) event.addKeyValue("companyDomain", companyDomain);
        event.addKeyValue("result", message);
        event.log("Pipeline stage completed");
        recordLog(companyId, pipelineStage(stage), level, message, elapsedMillis(startedAt));
    }

    private void recordLog(Long companyId, PipelineStage stage, PipelineLogLevel level,
                           String message, Long durationMs) {
        if (MDC.get("runId") != null) {
            pipelineLogging.record(companyId, stage, level, message, durationMs);
        }
    }

    private PipelineStage pipelineStage(String stage) {
        return switch (stage) {
            case "company_discovery" -> PipelineStage.DISCOVERY;
            case "website_research" -> PipelineStage.RESEARCH;
            case "evidence_extraction" -> PipelineStage.EXTRACTION;
            case "lead_qualification" -> PipelineStage.QUALIFICATION;
            case "rag_indexing" -> PipelineStage.RAG_INDEXING;
            default -> throw new IllegalArgumentException("Unknown pipeline stage: " + stage);
        };
    }

    private String stageLabel(String stage) {
        return stage.replace('_', ' ');
    }

    private long elapsedMillis(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    static List<ResearchEvidence> ragEvidenceForOfficialSite(String officialUrl,
                                                              List<ResearchEvidence> evidence) {
        String officialDomain = normalizedHost(officialUrl);
        if (officialDomain == null) return List.of();
        return evidence.stream()
                .filter(item -> "WEBSITE".equals(item.sourceType()))
                .filter(item -> officialDomain.equals(normalizedHost(item.sourceUrl())))
                .toList();
    }

    private static String normalizedHost(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? null : Company.normalizeDomain(host);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private String terminalStatus(PipelineMetrics metrics) {
        if (metrics.qualificationSuccessfulCount() == 0) return "FAILED";
        boolean incomplete = metrics.researchFailedCount() > 0
                || metrics.researchDisallowedCount() > 0
                || metrics.qualificationFailedCount() > 0
                || metrics.qualificationSkippedCount() > 0
                || metrics.qualificationInsufficientCount() > 0;
        return incomplete ? "PARTIALLY_COMPLETED" : "COMPLETED";
    }

    private String safeDomain(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? null : host.replaceFirst("^www\\.", "");
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private String readName(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null) return url;
            return host.replaceFirst("^www\\.", "");
        } catch (Exception exception) {
            return url;
        }
    }

    private record DiscoveryResult(String title, String url, String snippet, String sourceUrl,
                                   String industry, String location,
                                   WebsiteScraperService.ScrapeResult verifiedPage) {}
    private record DiscoveryBatch(List<DiscoveryResult> accepted, int candidateCount, int rejectedCount) {}
    private record RagIndexRequest(Company company, List<ResearchEvidence> evidence) {}
    private record ResearchProfile(String description, String services,
                                   List<ResearchEvidence> evidence, String failureReason,
                                   String scrapingStatus, String scrapingError) {}
    private record QualificationTask(String domain, Long companyId, long startedAt,
                                     CompletableFuture<LeadQualification> future) {}
    public record ResearchSnapshot(List<ResearchEvidence> evidence, String failureReason,
                                   String scrapingStatus, String scrapingError) {}

    private static final class PipelineCounters {
        private int rejectedCount;
        private int newCompanyCount;
        private int reusedCompanyCount;
        private int researchSuccessfulCount;
        private int researchFailedCount;
        private int researchDisallowedCount;
        private int evidenceCollectedCount;
        private int qualificationSuccessfulCount;
        private int qualificationFailedCount;
        private int qualificationSkippedCount;
        private int qualificationInsufficientCount;
        private int ragSuccessfulCount;
        private int ragFailedCount;
        private int ragSkippedCount;
        private int ragQueuedCount;

        private PipelineMetrics snapshot(long durationMs) {
            return new PipelineMetrics(rejectedCount, newCompanyCount, reusedCompanyCount,
                    researchSuccessfulCount, researchFailedCount, researchDisallowedCount,
                    evidenceCollectedCount, qualificationSuccessfulCount, qualificationFailedCount,
                    qualificationSkippedCount, qualificationInsufficientCount, ragSuccessfulCount,
                    ragFailedCount, ragSkippedCount, ragQueuedCount, 0, durationMs);
        }
    }
}
