package com.major.lead_scout.service;

import com.major.lead_scout.entity.AiAgentResult;
import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.OutreachDraft;
import com.major.lead_scout.repository.AiAgentResultRepository;
import com.major.lead_scout.repository.LeadRepository;
import com.major.lead_scout.repository.OutreachDraftRepository;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AiAgentService {
    private static final Logger logger = LoggerFactory.getLogger(AiAgentService.class);

    private final RagService ragService;
    private final AgentExecutionPersistenceService agentExecutionPersistence;
    private final AiAgentResultRepository aiAgentResults;
    private final PromptTemplateService prompts;
    private final AiOutputValidator outputValidator;
    private final LeadRepository leads;
    private final OutreachDraftRepository outreachDrafts;
    private final LlmProviderRegistry llmProviders;
    private final String provider;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final int timeoutMs;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public AiAgentService(RagService ragService,
                          AgentExecutionPersistenceService agentExecutionPersistence,
                          AiAgentResultRepository aiAgentResults,
                          PromptTemplateService prompts,
                          AiOutputValidator outputValidator,
                          LeadRepository leads,
                          OutreachDraftRepository outreachDrafts,
                          LlmProviderRegistry llmProviders,
                          @Value("${leadscout.llm.provider:openai-compatible}") String provider,
                          @Value("${leadscout.llm.api-key:}") String apiKey,
                          @Value("${leadscout.llm.base-url:}") String baseUrl,
                          @Value("${leadscout.llm.model:}") String model,
                          @Value("${leadscout.research.timeout-ms:8000}") int timeoutMs) {
        this.ragService = ragService;
        this.agentExecutionPersistence = agentExecutionPersistence;
        this.aiAgentResults = aiAgentResults;
        this.prompts = prompts;
        this.outputValidator = outputValidator;
        this.leads = leads;
        this.outreachDrafts = outreachDrafts;
        this.llmProviders = llmProviders;
        this.provider = provider;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.model = model;
        this.timeoutMs = timeoutMs;
    }

    @Transactional
    public AnalysisResult analyze(String ownerEmail, Long leadId) {
        LeadRecord lead = ownedLead(ownerEmail, leadId);
        AppUser owner = lead.getOwner();
        Long logId = agentExecutionPersistence.start(owner.getId(), "company-analysis", lead.getId());
        try {
            Company company = lead.getCompany();
            List<RagService.RagResult> context = ragService.retrieve(company,
                    "business summary industry products services challenges target market", 5);
            EvidenceBundle evidence = buildEvidence(context);
            PromptTemplateService.Prompt prompt = prompts.render(
                    "company-analysis", evidence.json(), "");
            JsonNode result = callJson("company_analysis", prompt);
            outputValidator.validateAnalysis(result, evidence.ids());
            AnalysisResult analysis = analysisResult(result, evidence);
            int version = persistResult(lead, "ANALYSIS", prompt.version(),
                    result, evidence, analysis.claimCitations());
            analysis = withVersion(analysis, version);
            String insights = analysis.businessSummary() + "\n\nVerified evidence:\n" + evidence.json();
            lead.setInsights(insights.substring(0, Math.min(insights.length(), 4000)));
            agentExecutionPersistence.succeed(logId,
                    "Company analysis completed with " + context.size() + " retrieved chunks");
            return analysis;
        } catch (Exception exception) {
            agentExecutionPersistence.fail(logId, safeFailureMessage(exception));
            throw exception;
        }
    }

    @Transactional
    public StrategyResult strategy(String ownerEmail, Long leadId) {
        LeadRecord lead = ownedLead(ownerEmail, leadId);
        return executeStrategy(lead).result();
    }

    private StrategyExecution executeStrategy(LeadRecord lead) {
        Long logId = agentExecutionPersistence.start(
                lead.getOwner().getId(), "strategy", lead.getId());
        try {
            Company company = lead.getCompany();
            List<RagService.RagResult> context = ragService.retrieve(company,
                    "business pain points needs decision makers outreach strategy", 5);
            EvidenceBundle evidence = buildEvidence(context);
            PromptTemplateService.Prompt prompt = prompts.render("strategy", evidence.json(), "");
            JsonNode result = callJson("strategy", prompt);
            outputValidator.validateStrategy(result, evidence.ids());
            StrategyResult strategy = strategyResult(result, evidence);
            int version = persistResult(lead, "STRATEGY", prompt.version(),
                    result, evidence, strategy.claimCitations());
            strategy = withVersion(strategy, version);
            agentExecutionPersistence.succeed(logId, "Strategy generation completed");
            return new StrategyExecution(strategy, evidence);
        } catch (Exception exception) {
            agentExecutionPersistence.fail(logId, safeFailureMessage(exception));
            throw exception;
        }
    }

    @Transactional
    public OutreachResult generateOutreach(String ownerEmail, Long leadId) {
        LeadRecord lead = ownedLead(ownerEmail, leadId);
        return generateOutreach(lead, executeStrategy(lead));
    }

    @Transactional
    public OutreachResult generateOutreach(String ownerEmail, Long leadId, StrategyResult strategy) {
        LeadRecord lead = ownedLead(ownerEmail, leadId);
        return generateOutreach(lead, new StrategyExecution(strategy, evidenceFromStrategy(strategy)));
    }

    @Transactional(readOnly = true)
    public List<OutreachVersionResult> outreachVersions(String ownerEmail, Long leadId) {
        LeadRecord lead = ownedLead(ownerEmail, leadId);
        return aiAgentResults.findByLeadAndResultTypeOrderByVersionDesc(lead, "OUTREACH")
                .stream()
                .map(result -> {
                    try {
                        JsonNode output = jsonMapper.readTree(result.getResultJson()).path("output");
                        JsonNode subject = output.path("subject").path("value");
                        JsonNode body = output.path("body").path("value");
                        if (!subject.isTextual() || !body.isTextual()) {
                            throw new IllegalStateException("Stored outreach version has an invalid shape.");
                        }
                        return new OutreachVersionResult(result.getVersion(), result.getCreatedAt(),
                                subject.asText(), body.asText());
                    } catch (Exception exception) {
                        throw new IllegalStateException("Could not read stored outreach version "
                                + result.getVersion(), exception);
                    }
                })
                .toList();
    }

    private OutreachResult generateOutreach(LeadRecord lead, StrategyExecution execution) {
        Long logId = agentExecutionPersistence.start(
                lead.getOwner().getId(), "outreach", lead.getId());
        try {
            StrategyResult strategy = execution.result();
            PromptTemplateService.Prompt prompt = prompts.render("outreach",
                    execution.evidence().json(), strategyJson(strategy));
            JsonNode result = callJson("outreach", prompt);
            outputValidator.validateOutreach(result, execution.evidence().ids());
            AiOutputValidator.ClaimValue subjectClaim =
                    outputValidator.claim(result.get("subject"), "subject", execution.evidence().ids());
            AiOutputValidator.ClaimValue bodyClaim =
                    outputValidator.claim(result.get("body"), "body", execution.evidence().ids());
            String subject = subjectClaim.value();
            String body = bodyClaim.value();
            if (subject.isBlank() || body.isBlank()) {
                throw new IllegalStateException("Outreach generation requires cited evidence for both subject and body.");
            }
            OutreachDraft draft = new OutreachDraft(lead, subject, body);
            draft.setStatus("DRAFT");
            outreachDrafts.save(draft);
            List<ClaimCitation> citations = List.of(
                    claimCitation("subject", subjectClaim, execution.evidence()),
                    claimCitation("body", bodyClaim, execution.evidence()));
            int version = persistResult(lead, "OUTREACH", prompt.version(),
                    result, execution.evidence(), citations);
            agentExecutionPersistence.succeed(logId, "Outreach draft generated and requires human approval");
            return new OutreachResult(draft.getId(), subject, body, draft.getStatus(), citations, version);
        } catch (Exception exception) {
            agentExecutionPersistence.fail(logId, safeFailureMessage(exception));
            throw exception;
        }
    }

    private JsonNode callJson(String operation, PromptTemplateService.Prompt prompt) {
        long startedAt = System.nanoTime();
        logger.atInfo()
                .addKeyValue("event", "ai.execution.started")
                .addKeyValue("operation", operation)
                .addKeyValue("provider", provider)
                .addKeyValue("model", model)
                .addKeyValue("promptVersion", prompt.version())
                .log("AI execution started");
        try {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException(
                        "LLM is not configured. Set LLM_API_KEY for the selected provider.");
            }
            JsonNode result = llmProviders.generateJson(provider, apiKey, baseUrl, model,
                    prompt.system(), prompt.user(), 0.2, timeoutMs);
            logger.atInfo()
                    .addKeyValue("event", "ai.execution.completed")
                    .addKeyValue("operation", operation)
                    .addKeyValue("provider", provider)
                    .addKeyValue("model", model)
                    .addKeyValue("durationMs",
                            java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt))
                    .log("AI execution completed");
            return result;
        } catch (RuntimeException exception) {
            logger.atError()
                    .addKeyValue("event", "ai.execution.failed")
                    .addKeyValue("operation", operation)
                    .addKeyValue("provider", provider)
                    .addKeyValue("model", model)
                    .addKeyValue("durationMs",
                            java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt))
                    .addKeyValue("errorType", exception.getClass().getSimpleName())
                    .setCause(exception)
                    .log("AI execution failed");
            throw exception;
        }
    }

    private LeadRecord ownedLead(String ownerEmail, Long leadId) {
        return leads.findOwnedWithCompanyByIdAndEmail(leadId, ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Lead not found"));
    }

    private EvidenceBundle buildEvidence(List<RagService.RagResult> context) {
        List<EvidenceCitation> citations = new ArrayList<>();
        for (RagService.RagResult result : context) {
            if (ResearchEvidence.isExtractionFailure(result.content())
                    || result.sourceUrl() == null || result.sourceUrl().isBlank()) continue;
            citations.add(new EvidenceCitation("E" + (citations.size() + 1),
                    result.sourceUrl(), result.content(), result.contentHash(),
                    result.extractedAt(), result.embeddingModel()));
        }
        if (citations.isEmpty()) {
            throw new InsufficientEvidenceException(
                    "Relevant company evidence is unavailable. Refresh website research before generating AI results.");
        }
        try {
            return new EvidenceBundle(jsonMapper.writeValueAsString(citations),
                    List.copyOf(citations));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize research evidence", exception);
        }
    }

    private EvidenceBundle evidenceFromStrategy(StrategyResult strategy) {
        Map<String, EvidenceCitation> citations = new LinkedHashMap<>();
        for (ClaimCitation claim : strategy.claimCitations()) {
            for (EvidenceCitation citation : claim.citations()) {
                citations.putIfAbsent(citation.id(), citation);
            }
        }
        try {
            List<EvidenceCitation> values = List.copyOf(citations.values());
            return new EvidenceBundle(jsonMapper.writeValueAsString(values), values);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize strategy evidence", exception);
        }
    }

    private AnalysisResult analysisResult(JsonNode result, EvidenceBundle evidence) {
        List<ClaimCitation> citations = new ArrayList<>();
        AiOutputValidator.ClaimValue summary = claim(result, "businessSummary", evidence, citations);
        AiOutputValidator.ClaimValue industry = claim(result, "industry", evidence, citations);
        AiOutputValidator.ClaimValue businessModel = claim(result, "businessModel", evidence, citations);
        AiOutputValidator.ClaimValue targetMarket = claim(result, "targetMarket", evidence, citations);
        return new AnalysisResult(summary.value(), industry.value(),
                claimValues(result, "products", evidence, citations),
                claimValues(result, "services", evidence, citations),
                businessModel.value(), targetMarket.value(),
                claimValues(result, "businessSignals", evidence, citations),
                claimValues(result, "potentialChallenges", evidence, citations),
                claimValues(result, "potentialRequirements", evidence, citations),
                List.copyOf(citations), 0);
    }

    private StrategyResult strategyResult(JsonNode result, EvidenceBundle evidence) {
        List<ClaimCitation> citations = new ArrayList<>();
        List<String> painPoints = claimValues(result, "painPoints", evidence, citations);
        AiOutputValidator.ClaimValue relevance = claim(result, "relevance", evidence, citations);
        List<String> supportingEvidence = claimValues(result, "supportingEvidence", evidence, citations);
        AiOutputValidator.ClaimValue recommendedRole = claim(result, "recommendedRole", evidence, citations);
        AiOutputValidator.ClaimValue outreachStrategy = claim(result, "outreachStrategy", evidence, citations);
        AiOutputValidator.ClaimValue communicationAngle = claim(result, "communicationAngle", evidence, citations);
        return new StrategyResult(painPoints, relevance.value(), supportingEvidence,
                recommendedRole.value(), outreachStrategy.value(), communicationAngle.value(),
                result.get("confidence").intValue(), List.copyOf(citations), 0);
    }

    private AiOutputValidator.ClaimValue claim(JsonNode result, String field, EvidenceBundle evidence,
                                               List<ClaimCitation> citations) {
        AiOutputValidator.ClaimValue value = outputValidator.claim(result.get(field), field, evidence.ids());
        citations.add(claimCitation(field, value, evidence));
        return value;
    }

    private List<String> claimValues(JsonNode result, String field, EvidenceBundle evidence,
                                     List<ClaimCitation> citations) {
        List<AiOutputValidator.ClaimValue> values =
                outputValidator.claims(result.get(field), field, evidence.ids());
        List<String> output = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            AiOutputValidator.ClaimValue value = values.get(i);
            citations.add(claimCitation(field + "[" + i + "]", value, evidence));
            output.add(value.value());
        }
        return List.copyOf(output);
    }

    private ClaimCitation claimCitation(String field, AiOutputValidator.ClaimValue value,
                                        EvidenceBundle evidence) {
        Map<String, EvidenceCitation> byId = new LinkedHashMap<>();
        for (EvidenceCitation citation : evidence.citations()) byId.put(citation.id(), citation);
        List<EvidenceCitation> sources = value.citations().stream().map(byId::get).toList();
        return new ClaimCitation(field, value.value(), sources);
    }

    private int persistResult(LeadRecord lead, String type, String promptVersion, JsonNode output,
                              EvidenceBundle evidence, List<ClaimCitation> claimCitations) {
        int version = aiAgentResults.findFirstByLeadAndResultTypeOrderByVersionDesc(lead, type)
                .map(AiAgentResult::getVersion).orElse(0) + 1;
        try {
            ObjectNode snapshot = jsonMapper.createObjectNode();
            snapshot.set("output", output);
            snapshot.set("evidence", jsonMapper.readTree(jsonMapper.writeValueAsString(evidence.citations())));
            snapshot.set("claimCitations",
                    jsonMapper.readTree(jsonMapper.writeValueAsString(claimCitations)));
            String serialized = jsonMapper.writeValueAsString(snapshot);
            if (serialized.getBytes(StandardCharsets.UTF_8).length > 60000) {
                throw new IllegalStateException("Generated AI result exceeds the persistence size limit.");
            }
            aiAgentResults.saveAndFlush(new AiAgentResult(lead.getOwner(), lead, type, version,
                    promptVersion, model, serialized));
            return version;
        } catch (Exception exception) {
            if (exception instanceof IllegalStateException stateException) throw stateException;
            throw new IllegalStateException("Could not persist AI result", exception);
        }
    }

    private String strategyJson(StrategyResult strategy) {
        try {
            return jsonMapper.writeValueAsString(strategy);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize sales strategy", exception);
        }
    }

    private AnalysisResult withVersion(AnalysisResult result, int version) {
        return new AnalysisResult(result.businessSummary(), result.industry(), result.products(),
                result.services(), result.businessModel(), result.targetMarket(), result.businessSignals(),
                result.potentialChallenges(), result.potentialRequirements(), result.claimCitations(), version);
    }

    private StrategyResult withVersion(StrategyResult result, int version) {
        return new StrategyResult(result.painPoints(), result.relevance(), result.supportingEvidence(),
                result.recommendedRole(), result.outreachStrategy(), result.communicationAngle(),
                result.confidence(), result.claimCitations(), version);
    }

    private String safeFailureMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? "Agent execution failed" : message.substring(0, Math.min(message.length(), 2000));
    }

    public record EvidenceCitation(String id, String sourceUrl, String quote, String contentHash,
                                   java.time.Instant extractedAt, String embeddingModel) {}
    public record ClaimCitation(String field, String text, List<EvidenceCitation> citations) {}
    private record EvidenceBundle(String json, List<EvidenceCitation> citations) {
        Set<String> ids() {
            return citations.stream().map(EvidenceCitation::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
    }
    private record StrategyExecution(StrategyResult result, EvidenceBundle evidence) {}

    public record AnalysisResult(String businessSummary, String industry, List<String> products,
                                 List<String> services, String businessModel, String targetMarket,
                                 List<String> businessSignals, List<String> potentialChallenges,
                                 List<String> potentialRequirements, List<ClaimCitation> claimCitations,
                                 int resultVersion) {}
    public record StrategyResult(List<String> painPoints, String relevance,
                                 List<String> supportingEvidence, String recommendedRole,
                                 String outreachStrategy, String communicationAngle, int confidence,
                                 List<ClaimCitation> claimCitations, int resultVersion) {}
    public record OutreachResult(Long id, String subject, String body, String status,
                                 List<ClaimCitation> claimCitations, int resultVersion) {}
    public record OutreachVersionResult(int version, java.time.Instant createdAt,
                                        String subject, String body) {}
}
