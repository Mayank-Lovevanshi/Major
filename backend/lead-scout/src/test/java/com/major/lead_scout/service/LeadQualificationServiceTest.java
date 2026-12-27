package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.QualificationContext;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadQualification;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.repository.LeadQualificationRepository;
import com.major.lead_scout.repository.LeadRepository;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.slf4j.event.KeyValuePair;
import ch.qos.logback.classic.spi.ILoggingEvent;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LeadQualificationServiceTest {
    private static final String QUOTE = "Company makes analytics software for hospitals";
    private static final String SIGNAL_QUOTE = QUOTE + " and is hiring a data operations lead";
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void missingContextRemainsUnclassifiedWithoutCallingAi() {
        Fixture fixture = fixture();

        LeadQualification result = fixture.service().qualify(
                fixture.lead(), null, evidence(), null);

        assertEquals("INSUFFICIENT_DATA", result.getStatus());
        assertNull(result.getScore());
        assertNull(result.getCategory());
        verifyNoInteractions(fixture.llm());
    }

    @Test
    void sparseResearchRemainsInsufficientInsteadOfProducingAColdScore() {
        Fixture fixture = fixture();

        LeadQualification result = fixture.service().qualify(fixture.lead(), context(List.of()),
                List.of(new ResearchEvidence("site-1", "A short title", "https://example.com",
                        "WEBSITE", "2026-12-27T00:00:00Z")), null);

        assertEquals("INSUFFICIENT_DATA", result.getStatus());
        assertNull(result.getScore());
        assertNull(result.getCategory());
        verifyNoInteractions(fixture.llm());
    }

    @Test
    void invalidResearchSourceIsInsufficientAndDoesNotCallAi() {
        Fixture fixture = fixture();

        LeadQualification result = fixture.service().qualify(fixture.lead(), context(List.of()),
                List.of(new ResearchEvidence("site-1", SIGNAL_QUOTE, "file:///private/data",
                        "WEBSITE", "2026-12-27T00:00:00Z")), null);

        assertEquals("INSUFFICIENT_DATA", result.getStatus());
        verifyNoInteractions(fixture.llm());
    }

    @Test
    void scoresAreSummedAndThresholdBoundariesAreAppliedDeterministically() throws Exception {
        assertQualifiedScore(new int[]{20, 10, 10, 4, 0, 0}, 44, "COLD");
        assertQualifiedScore(new int[]{20, 10, 10, 5, 0, 0}, 45, "WARM");
        assertQualifiedScore(new int[]{30, 20, 20, 4, 0, 0}, 74, "WARM");
        assertQualifiedScore(new int[]{30, 20, 20, 5, 0, 0}, 75, "HOT");
    }

    @Test
    void missingEvidenceForMandatoryCriteriaPreventsClassification() throws Exception {
        Fixture fixture = fixture();
        stubResponse(fixture.llm(), output(new int[]{30, 20, 20, 15, 10, 5},
                List.of("M1"), "UNKNOWN"));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of("Must serve hospitals")), evidence(), null);

        assertEquals("INSUFFICIENT_DATA", result.getStatus());
        assertNull(result.getScore());
        assertNull(result.getCategory());
        assertTrue(result.getMissingInformationJson().contains("Must serve hospitals"));
    }

    @Test
    void aVerifiedMandatoryCriterionThatIsNotMetPreventsHotClassification() throws Exception {
        Fixture fixture = fixture();
        stubResponse(fixture.llm(), output(new int[]{30, 20, 20, 15, 10, 5},
                List.of("M1"), "NOT_MET"));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of("Must serve hospitals")), evidence(), null);

        assertEquals("QUALIFIED", result.getStatus());
        assertEquals(100, result.getScore());
        assertEquals("COLD", result.getCategory());
        assertTrue(result.getSummary().contains("mandatory qualification criterion was not met"));
    }

    @Test
    void negativeAndOverLimitDimensionScoresFailQualification() throws Exception {
        for (int invalidScore : new int[]{-1, 31}) {
            Fixture fixture = fixture();
            int[] scores = {30, 20, 20, 15, 10, 5};
            scores[0] = invalidScore;
            stubResponse(fixture.llm(), output(scores, List.of(), null));

            LeadQualification result = fixture.service().qualify(fixture.lead(),
                    context(List.of()), evidence(), null);

            assertEquals("FAILED", result.getStatus());
            assertTrue(result.getFailureReason().contains("invalid score values"));
        }
    }

    @Test
    void fabricatedEvidenceQuoteFailsInsteadOfAwardingPoints() throws Exception {
        Fixture fixture = fixture();
        JsonNode response = output(new int[]{30, 20, 20, 15, 10, 5}, List.of(), null);
        String invalid = jsonMapper.writeValueAsString(response).replace(QUOTE, "We are hiring one hundred people");
        stubResponse(fixture.llm(), jsonMapper.readTree(invalid));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("FAILED", result.getStatus());
        assertTrue(result.getFailureReason().contains("quote not present in evidenceId"));
        verify(fixture.llm(), times(2)).generateJson(anyString(), anyString(), anyString(), anyString(),
                anyString(), anyString(), anyDouble(), anyInt());
    }

    @Test
    void citationSchemaMismatchReportsTheExactMissingAndUnexpectedFields() throws Exception {
        Fixture fixture = fixture();
        String response = jsonMapper.writeValueAsString(output(
                new int[]{30, 20, 20, 15, 10, 5}, List.of(), null))
                .replace("\"evidenceId\"", "\"id\"");
        stubResponse(fixture.llm(), jsonMapper.readTree(response));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("FAILED", result.getStatus());
        assertTrue(result.getFailureReason().contains("missing fields=[evidenceId]"));
        assertTrue(result.getFailureReason().contains("unexpected fields=[id]"));
    }

    @Test
    void scoreEvidenceRequiresAQuoteFromTheCitedEvidenceRecord() throws Exception {
        Fixture fixture = fixture();
        String response = jsonMapper.writeValueAsString(output(
                new int[]{30, 20, 20, 15, 10, 5}, List.of(), null))
                .replace(QUOTE, "An unsupported company claim");
        stubResponse(fixture.llm(), jsonMapper.readTree(response));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("FAILED", result.getStatus());
        assertTrue(result.getFailureReason().contains("quote not present in evidenceId 'site-1'"));
    }

    @Test
    void providerFailureIsPersistedAsFailed() {
        Fixture fixture = fixture();
        when(fixture.llm().generateJson(anyString(), anyString(), anyString(), anyString(), anyString(),
                anyString(), anyDouble(), anyInt())).thenThrow(new IllegalStateException("LLM unavailable"));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("FAILED", result.getStatus());
        assertEquals("LLM unavailable", result.getFailureReason());
    }

    @Test
    void mandatoryCriteriaMismatchLogsExpectedReceivedAndMismatchDetails() throws Exception {
        Fixture fixture = fixture();
        stubResponse(fixture.llm(), output(new int[]{30, 20, 20, 15, 10, 5},
                List.of("M1", "M3", "M1"), null));
        Logger qualificationLogger = (Logger) LoggerFactory.getLogger(LeadQualificationService.class);
        Level previousLevel = qualificationLogger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        qualificationLogger.setLevel(Level.DEBUG);
        qualificationLogger.addAppender(appender);
        try {
            LeadQualification result = fixture.service().qualify(fixture.lead(),
                    context(List.of("A", "B"), List.of("Optional X")), evidence(), null, "77");

            assertEquals("FAILED", result.getStatus());
            ILoggingEvent warning = appender.list.stream()
                    .filter(event -> "lead_qualification.criteria_validation_failed"
                            .equals(keyValues(event).get("event")))
                    .findFirst().orElseThrow();
            Map<String, Object> diagnostics = keyValues(warning);
            assertEquals("77", diagnostics.get("pipelineId"));
            assertEquals(List.of("M1", "M2"), diagnostics.get("expectedMandatoryCriteriaIds"));
            assertEquals(List.of("M1", "M3", "M1"), diagnostics.get("receivedMandatoryCriteriaIds"));
            assertEquals(List.of("M2"), diagnostics.get("missingCriteriaIds"));
            assertEquals(List.of("M1"), diagnostics.get("duplicateCriteriaIds"));
            assertEquals(List.of("M3"), diagnostics.get("unexpectedCriteriaIds"));
            assertEquals("AI response must assess each mandatory criterion exactly once",
                    diagnostics.get("validationFailureReason"));

            ILoggingEvent request = appender.list.stream()
                    .filter(event -> "lead_qualification.llm_request".equals(keyValues(event).get("event")))
                    .findFirst().orElseThrow();
            assertEquals(2, keyValues(request).get("expectedMandatoryCriteriaCount"));
            assertEquals(1, keyValues(request).get("expectedOptionalCriteriaCount"));
            ILoggingEvent response = appender.list.stream()
                    .filter(event -> "lead_qualification.llm_response".equals(keyValues(event).get("event")))
                    .findFirst().orElseThrow();
            assertEquals(List.of("M1", "M3", "M1"),
                    keyValues(response).get("receivedMandatoryCriteriaIds"));
            assertEquals("openai-compatible", keyValues(response).get("provider"));
            assertEquals("test-model", keyValues(response).get("model"));
        } finally {
            qualificationLogger.detachAppender(appender);
            qualificationLogger.setLevel(previousLevel);
            appender.stop();
        }
    }

    @Test
    void stableCriterionIdsKeepDescriptionsSeparateAndArePersisted() throws Exception {
        Fixture fixture = fixture();
        stubResponse(fixture.llm(), outputWithCriteria(new int[]{30, 20, 20, 15, 10, 5},
                List.of("M1", "M2"), List.of("O1", "O2", "O3", "O4", "O5"), null));
        Logger qualificationLogger = (Logger) LoggerFactory.getLogger(LeadQualificationService.class);
        Level previousLevel = qualificationLogger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        qualificationLogger.setLevel(Level.DEBUG);
        qualificationLogger.addAppender(appender);
        try {
            LeadQualification result = fixture.service().qualify(fixture.lead(),
                    context(List.of("Serve hospitals.", "Support analytics"), List.of(
                            "Uses cloud tools", "Has a growing team", "Supports integrations",
                            "Is expanding", "Has an identified budget owner")),
                    evidence(), null, "qualification-88");

            assertEquals("QUALIFIED", result.getStatus());
            JsonNode persisted = jsonMapper.readTree(result.getCriteriaAssessmentJson());
            assertEquals("M1", persisted.get(0).get("criterionId").asText());
            assertEquals("Serve hospitals.", persisted.get(0).get("description").asText());
            assertEquals("O1", persisted.get(2).get("criterionId").asText());
            assertEquals("Uses cloud tools", persisted.get(2).get("description").asText());
            ILoggingEvent request = appender.list.stream()
                    .filter(event -> "lead_qualification.llm_request".equals(keyValues(event).get("event")))
                    .findFirst().orElseThrow();
            assertEquals(List.of("M1", "M2"), ((List<?>) keyValues(request)
                    .get("expectedMandatoryCriteria")).stream()
                    .map(item -> ((Map<?, ?>) item).get("criterionId")).toList());
            assertEquals(5, keyValues(request).get("expectedOptionalCriteriaCount"));
            ILoggingEvent response = appender.list.stream()
                    .filter(event -> "lead_qualification.llm_response".equals(keyValues(event).get("event")))
                    .findFirst().orElseThrow();
            assertEquals(List.of("O1", "O2", "O3", "O4", "O5"),
                    keyValues(response).get("receivedOptionalCriteriaIds"));
        } finally {
            qualificationLogger.detachAppender(appender);
            qualificationLogger.setLevel(previousLevel);
            appender.stop();
        }
    }

    @Test
    void invalidResponseGetsOnlyOneCorrectiveRetryWithValidationDetails() throws Exception {
        Fixture fixture = fixture();
        JsonNode missingOptional = output(new int[]{30, 20, 20, 15, 10, 5}, List.of(), null);
        JsonNode valid = outputWithCriteria(new int[]{30, 20, 20, 15, 10, 5},
                List.of(), List.of("O1"), null);
        when(fixture.llm().generateJson(anyString(), anyString(), anyString(), anyString(), anyString(),
                anyString(), anyDouble(), anyInt())).thenReturn(missingOptional, valid);

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of(), List.of("Uses cloud tools")), evidence(), null);

        assertEquals("QUALIFIED", result.getStatus());
        verify(fixture.llm(), times(2)).generateJson(anyString(), anyString(), anyString(), anyString(),
                anyString(), anyString(), anyDouble(), anyInt());
        org.mockito.ArgumentCaptor<String> prompt = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(fixture.llm(), times(2)).generateJson(anyString(), anyString(), anyString(), anyString(),
                anyString(), prompt.capture(), anyDouble(), anyInt());
        assertTrue(prompt.getAllValues().get(1).contains("AI response must assess each optional criterion exactly once"));
        assertTrue(prompt.getAllValues().get(1).contains("O1"));
    }

    @Test
    void optionalCriterionNotMetDoesNotGateOtherwiseQualifiedLead() throws Exception {
        Fixture fixture = fixture();
        String response = jsonMapper.writeValueAsString(outputWithCriteria(
                new int[]{30, 20, 20, 15, 10, 5}, List.of(), List.of("O1"), null))
                .replace("\"criterionId\":\"O1\",\"status\":\"MET\"",
                        "\"criterionId\":\"O1\",\"status\":\"NOT_MET\"");
        stubResponse(fixture.llm(), jsonMapper.readTree(response));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of(), List.of("Uses cloud tools")), evidence(), null);

        assertEquals("QUALIFIED", result.getStatus());
        assertEquals(100, result.getScore());
        assertEquals("HOT", result.getCategory());
        assertTrue(result.getCriteriaAssessmentJson().contains("\"status\":\"NOT_MET\""));
    }

    @Test
    void criterionIdsAreNotTrimmedOrOtherwiseModified() throws Exception {
        Fixture fixture = fixture();
        String invalidId = jsonMapper.writeValueAsString(
                output(new int[]{30, 20, 20, 15, 10, 5}, List.of("M1"), null))
                .replace("\"criterionId\":\"M1\"", "\"criterionId\":\"M1 \"");
        stubResponse(fixture.llm(), jsonMapper.readTree(invalidId));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of("Must serve hospitals.")), evidence(), null);

        assertEquals("FAILED", result.getStatus());
        assertTrue(result.getFailureReason().contains("unknown or duplicate mandatory criterion ID"));
        verify(fixture.llm(), times(2)).generateJson(anyString(), anyString(), anyString(), anyString(),
                anyString(), anyString(), anyDouble(), anyInt());
    }

    @Test
    void evidenceQuoteValidationAcceptsOnlySourceTextAfterUnicodeAndWhitespaceNormalization() throws Exception {
        Fixture fixture = fixture();
        JsonNode formattedQuote = output(new int[]{30, 20, 20, 15, 10, 5}, List.of(), null);
        String serialized = jsonMapper.writeValueAsString(formattedQuote)
                .replace("Company makes analytics software", "Company\u200b makes\u00a0analytics software");
        stubResponse(fixture.llm(), jsonMapper.readTree(serialized));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("QUALIFIED", result.getStatus());
    }

    @Test
    void citationMismatchLogsBoundedSourceAndReturnedAndNormalizedQuotes() throws Exception {
        Fixture fixture = fixture();
        JsonNode response = output(new int[]{30, 20, 20, 15, 10, 5}, List.of(), null);
        String invalid = jsonMapper.writeValueAsString(response).replace(QUOTE, "Fabricated company claim");
        stubResponse(fixture.llm(), jsonMapper.readTree(invalid));
        Logger qualificationLogger = (Logger) LoggerFactory.getLogger(LeadQualificationService.class);
        Level previousLevel = qualificationLogger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        qualificationLogger.setLevel(Level.DEBUG);
        qualificationLogger.addAppender(appender);
        try {
            fixture.service().qualify(fixture.lead(), context(List.of()), evidence(), null, "citation-run");

            Map<String, Object> diagnostics = appender.list.stream()
                    .filter(event -> "lead_qualification.citation_validation_failed"
                            .equals(keyValues(event).get("event")))
                    .map(this::keyValues).findFirst().orElseThrow();
            assertEquals("site-1", diagnostics.get("evidenceId"));
            assertEquals("Fabricated company claim", diagnostics.get("returnedQuote"));
            assertEquals("Fabricated company claim", diagnostics.get("normalizedQuote"));
            assertTrue(((String) diagnostics.get("sourceText")).length() <= 503);
            assertTrue(((String) diagnostics.get("sourceText")).startsWith(QUOTE));
        } finally {
            qualificationLogger.detachAppender(appender);
            qualificationLogger.setLevel(previousLevel);
            appender.stop();
        }
    }

    @Test
    void buyingSignalPointsRequireAQuoteThatActuallyDescribesASignal() throws Exception {
        Fixture fixture = fixture();
        String response = jsonMapper.writeValueAsString(output(new int[]{0, 0, 20, 0, 0, 0},
                List.of(), null)).replace(SIGNAL_QUOTE, QUOTE);
        stubResponse(fixture.llm(), jsonMapper.readTree(response));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("FAILED", result.getStatus());
        assertTrue(result.getFailureReason().contains("Buying-signal points require direct evidence"));
    }

    @Test
    void contradictoryIndependentSourcesKeepTheLeadUnclassified() throws Exception {
        Fixture fixture = fixture();
        String response = jsonMapper.writeValueAsString(output(
                new int[]{30, 20, 20, 15, 10, 5}, List.of(), null))
                .replace("\"contradictions\":[]", "\"contradictions\":[{\"description\":\"Conflicting company size\","
                        + "\"evidence\":[{\"evidenceId\":\"site-1\",\"quote\":\"" + QUOTE + "\"},"
                        + "{\"evidenceId\":\"site-2\",\"quote\":\"" + QUOTE + "\"}]}]");
        stubResponse(fixture.llm(), jsonMapper.readTree(response));
        List<ResearchEvidence> evidence = List.of(
                new ResearchEvidence("site-1", SIGNAL_QUOTE, "https://example.com/company", "WEBSITE", "2026-12-27T00:00:00Z"),
                new ResearchEvidence("site-2", SIGNAL_QUOTE, "https://news.example.com/company", "NEWS", "2026-12-27T00:00:00Z"));

        LeadQualification result = fixture.service().qualify(fixture.lead(), context(List.of()), evidence, null);

        assertEquals("INSUFFICIENT_DATA", result.getStatus());
        assertNull(result.getScore());
        assertTrue(result.getMissingInformationJson().contains("Conflicting company size"));
    }

    @Test
    void requalificationUsesTheAuthenticatedOwnersLeadAndSavedEvidence() throws Exception {
        Fixture fixture = fixture();
        QualificationContext context = context(List.of());
        LeadQualification previous = new LeadQualification(fixture.lead(), "FAILED",
                LeadQualificationService.MODEL_VERSION, jsonMapper.writeValueAsString(context),
                jsonMapper.writeValueAsString(evidence()));
        when(fixture.qualifications().findFirstByLeadOrderByCreatedAtDescIdDesc(fixture.lead()))
                .thenReturn(Optional.of(previous));
        when(fixture.leads().findOwnedWithCompanyByIdAndEmail(15L, "owner@example.com"))
                .thenReturn(Optional.of(fixture.lead()));
        stubResponse(fixture.llm(), output(new int[]{30, 20, 20, 15, 10, 5}, List.of(), null));

        LeadQualification result = fixture.service().requalify("owner@example.com", 15L, null);

        assertEquals("QUALIFIED", result.getStatus());
        assertEquals(100, result.getScore());
        verify(fixture.leads()).findOwnedWithCompanyByIdAndEmail(15L, "owner@example.com");
    }

    @Test
    void requalificationCannotAccessAnotherOwnersLead() {
        Fixture fixture = fixture();
        when(fixture.leads().findOwnedWithCompanyByIdAndEmail(16L, "attacker@example.com"))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> fixture.service().requalify("attacker@example.com", 16L, context(List.of())));

        verify(fixture.qualifications(), never()).saveAndFlush(any());
        verifyNoInteractions(fixture.llm());
    }

    private void assertQualifiedScore(int[] scores, int expectedScore, String category) throws Exception {
        Fixture fixture = fixture();
        stubResponse(fixture.llm(), output(scores, List.of(), null));

        LeadQualification result = fixture.service().qualify(fixture.lead(),
                context(List.of()), evidence(), null);

        assertEquals("QUALIFIED", result.getStatus());
        assertEquals(expectedScore, result.getScore());
        assertEquals(category, result.getCategory());
        verify(fixture.lead()).setScore(expectedScore);
        verify(fixture.lead()).setCategory(category);
    }

    private Fixture fixture() {
        LeadQualificationRepository qualifications = mock(LeadQualificationRepository.class);
        LeadRepository leads = mock(LeadRepository.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        LeadRecord lead = mock(LeadRecord.class);
        Company company = mock(Company.class);
        when(lead.getId()).thenReturn(15L);
        when(lead.getCompany()).thenReturn(company);
        when(company.getName()).thenReturn("Northstar Health");
        when(qualifications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(qualifications.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(leads.findById(15L)).thenReturn(Optional.of(lead));
        LeadQualificationService service = new LeadQualificationService(qualifications, leads, llm,
                "openai-compatible", "test-key", "", "test-model", 1000, 75, 45);
        return new Fixture(service, qualifications, leads, llm, lead);
    }

    private void stubResponse(LlmProviderRegistry llm, JsonNode response) {
        when(llm.generateJson(anyString(), anyString(), anyString(), anyString(), anyString(),
                anyString(), anyDouble(), anyInt())).thenReturn(response);
    }

    private JsonNode output(int[] scores, List<String> mandatory, String mandatoryStatus) throws Exception {
        return outputWithCriteria(scores, mandatory, List.of(), mandatoryStatus);
    }

    private JsonNode outputWithCriteria(int[] scores, List<String> mandatory, List<String> optional,
                                        String mandatoryStatus) throws Exception {
        int[] maximums = {30, 20, 20, 15, 10, 5};
        String[] keys = {"business_product_fit", "industry_relevance", "business_need_buying_signals",
                "company_profile_fit", "geographic_relevance", "evidence_quality"};
        List<Map<String, Object>> dimensions = new ArrayList<>();
        for (int i = 0; i < keys.length; i++) {
            List<Map<String, String>> citations = scores[i] > 0
                    ? List.of(Map.of("evidenceId", "site-1",
                    "quote", i == 2 ? SIGNAL_QUOTE : QUOTE))
                    : List.of();
            dimensions.add(Map.of("key", keys[i], "points", scores[i], "maximumPoints", maximums[i],
                    "explanation", scores[i] > 0 ? "The source supports this fit." : "",
                    "evidence", citations));
        }
        List<Map<String, Object>> assessments = mandatory.stream().map(criterion -> Map.<String, Object>of(
                "criterionId", criterion, "status", mandatoryStatus == null ? "MET" : mandatoryStatus,
                "evidence", mandatoryStatus == null || !"UNKNOWN".equals(mandatoryStatus)
                        ? List.of(Map.of("evidenceId", "site-1", "quote", QUOTE)) : List.of())).toList();
        List<Map<String, Object>> optionalAssessments = optional.stream().map(criterion ->
                Map.<String, Object>of("criterionId", criterion, "status", "MET",
                        "evidence", List.of(Map.of("evidenceId", "site-1", "quote", QUOTE)))).toList();
        Map<String, Object> response = Map.of(
                "dimensions", dimensions,
                "mandatoryCriteriaAssessment", assessments,
                "optionalCriteriaAssessment", optionalAssessments,
                "verifiedIndustry", Map.of("value", "Healthcare",
                        "evidence", List.of(Map.of("evidenceId", "site-1", "quote", QUOTE))),
                "verifiedLocation", Map.of("value", "", "evidence", List.of()),
                "missingInformation", List.of(),
                "contradictions", List.of(),
                "summary", "The company has evidence-backed potential fit.",
                "confidenceScore", 90);
        return jsonMapper.readTree(jsonMapper.writeValueAsString(response));
    }

    private QualificationContext context(List<String> mandatory) {
        return context(mandatory, List.of());
    }

    private QualificationContext context(List<String> mandatory, List<String> optional) {
        return new QualificationContext("Analytics platform for healthcare operations",
                List.of("Healthcare"), List.of("United States"), "100-1000 employees",
                "Mid-market healthcare providers", List.of("Reporting burden"), mandatory, optional);
    }

    private Map<String, Object> keyValues(ILoggingEvent event) {
        return event.getKeyValuePairs().stream()
                .collect(java.util.stream.Collectors.toMap(pair -> pair.key, pair -> pair.value));
    }

    private List<ResearchEvidence> evidence() {
        return List.of(new ResearchEvidence("site-1", SIGNAL_QUOTE, "https://example.com/company",
                "WEBSITE", "2026-12-27T00:00:00Z"));
    }

    private record Fixture(LeadQualificationService service,
                           LeadQualificationRepository qualifications,
                           LeadRepository leads, LlmProviderRegistry llm, LeadRecord lead) {}
}
