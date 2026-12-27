package com.major.lead_scout.service;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagChunk;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.RagChunkRepository;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RagEvaluationTest {
    private static final String PROVIDER = "openai-compatible";
    private static final String MODEL = "benchmark-model";
    private static final String PROFILE = "benchmark-profile";
    private static final long OWNER_ID = 73L;

    @Test
    void benchmarkMeasuresRetrievalPrecisionRecallAndEvidenceGrounding() throws Exception {
        JsonNode benchmark;
        try (var stream = getClass().getResourceAsStream("/rag/benchmark.json")) {
            benchmark = JsonMapper.builder().build().readTree(stream);
        }
        RagChunkRepository repository = mock(RagChunkRepository.class);
        LlmProviderRegistry providers = mock(LlmProviderRegistry.class);
        when(providers.embeddingProfile(PROVIDER, "https://example.test", MODEL, 2))
                .thenReturn(PROFILE);
        when(providers.embed(eq(PROVIDER), anyString(), eq("https://example.test"), eq(MODEL),
                anyString(), eq("RETRIEVAL_QUERY"), eq(2), eq(1000)))
                .thenAnswer(invocation -> vector(benchmark, invocation.getArgument(4)));
        CompanyRepository companies = mock(CompanyRepository.class);
        Company lockedCompany = company();
        when(companies.findByIdForUpdate(anyLong())).thenReturn(Optional.of(lockedCompany));
        RagService rag = new RagService(repository,
                new RagChunkPersistenceService(repository, companies),
                providers, PROVIDER, "test-key",
                "https://example.test", MODEL, 2, 1000, 100, 5, 0.35, 5);

        int truePositive = 0;
        int falsePositive = 0;
        int falseNegative = 0;
        int groundedClaims = 0;
        int expectedClaims = 0;
        for (JsonNode scenario : benchmark) {
            Company company = company();
            List<RagChunk> chunks = chunks(scenario.path("chunks"), company);
            when(repository.findByCompanyAndOwner_IdAndEmbeddingProfile(
                    company, OWNER_ID, PROFILE)).thenReturn(chunks);

            List<RagService.RagResult> retrieved =
                    rag.retrieve(company, scenario.path("question").asText(), 5);
            Set<String> expected = strings(scenario.path("expectedEvidence"));
            Set<String> actual = new HashSet<>();
            for (RagService.RagResult result : retrieved) {
                String matchingId = scenario.path("chunks").valueStream()
                        .filter(chunk -> chunk.path("text").asText().equals(result.content()))
                        .map(chunk -> chunk.path("id").asText())
                        .findFirst().orElseThrow();
                actual.add(matchingId);
            }
            for (String id : actual) if (expected.contains(id)) truePositive++;
            for (String id : actual) if (!expected.contains(id)) falsePositive++;
            for (String id : expected) if (!actual.contains(id)) falseNegative++;

            String retrievedText = retrieved.stream().map(RagService.RagResult::content)
                    .reduce("", (left, right) -> left + " " + right).toLowerCase(Locale.ROOT);
            for (JsonNode fact : scenario.path("expectedFacts")) {
                expectedClaims++;
                if (retrievedText.contains(fact.asText().toLowerCase(Locale.ROOT))) groundedClaims++;
            }
            for (JsonNode unsupported : scenario.path("unsupportedClaims")) {
                assertTrue(!retrievedText.contains(unsupported.asText().toLowerCase(Locale.ROOT)),
                        "Unsupported claim was present in the retrieved evidence");
            }
        }

        double precision = (double) truePositive / (truePositive + falsePositive);
        double recall = (double) truePositive / (truePositive + falseNegative);
        double factualGrounding = (double) groundedClaims / expectedClaims;
        System.out.printf(Locale.ROOT,
                "RAG benchmark: precision=%.2f recall=%.2f factual-grounding=%.2f%n",
                precision, recall, factualGrounding);
        assertTrue(precision >= 0.9);
        assertTrue(recall >= 0.9);
        assertTrue(factualGrounding >= 0.9);
    }

    private double[] vector(JsonNode benchmark, String question) {
        for (JsonNode scenario : benchmark) {
            if (scenario.path("question").asText().equals(question)) {
                return vector(scenario.path("queryVector"));
            }
        }
        throw new IllegalArgumentException("Question is not present in the benchmark dataset.");
    }

    private List<RagChunk> chunks(JsonNode values, Company company) {
        List<RagChunk> chunks = new ArrayList<>();
        for (JsonNode item : values) {
            RagChunk chunk = new RagChunk(company.getOwner(), company, PROFILE,
                    "https://northstar.example/research", item.path("text").asText(),
                    item.path("id").asText());
            chunk.setEmbeddingJson(JsonMapper.builder().build()
                    .writeValueAsString(vector(item.path("vector"))));
            chunk.setContentHash("website-content-hash");
            chunk.setEmbeddingModel(PROVIDER + ":" + MODEL + ":2");
            chunks.add(chunk);
        }
        return List.copyOf(chunks);
    }

    private double[] vector(JsonNode values) {
        double[] vector = new double[values.size()];
        for (int index = 0; index < values.size(); index++) vector[index] = values.get(index).doubleValue();
        return vector;
    }

    private Set<String> strings(JsonNode values) {
        Set<String> strings = new HashSet<>();
        values.forEach(value -> strings.add(value.asText()));
        return strings;
    }

    private Company company() {
        AppUser owner = mock(AppUser.class);
        when(owner.getId()).thenReturn(OWNER_ID);
        Company company = mock(Company.class);
        when(company.getId()).thenReturn(1L);
        when(company.getOwner()).thenReturn(owner);
        return company;
    }
}
