package com.major.lead_scout.service;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagChunk;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.RagChunkRepository;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagServiceTest {
    private static final String PROVIDER = "openai-compatible";
    private static final String MODEL = "test-model";
    private static final String PROFILE = "profile-hash";
    private static final String MODEL_TAG = PROVIDER + ":" + MODEL + ":2";

    @Test
    void rejectsInvalidDimensionNonFiniteAndZeroEmbeddingsBeforeSaving() {
        for (double[] invalid : List.of(new double[]{1}, new double[]{Double.NaN, 1}, new double[]{0, 0})) {
            RagChunkRepository repository = mock(RagChunkRepository.class);
            LlmProviderRegistry providers = providers();
            when(providers.embed(eq(PROVIDER), anyString(), anyString(), eq(MODEL),
                    anyString(), eq("RETRIEVAL_DOCUMENT"), eq(2), eq(1000))).thenReturn(invalid);
            RagService service = service(repository, providers, 2, 0.35, 5);

            assertThrows(IllegalArgumentException.class, () -> service.indexCompany(company("Northstar facts.")));
            verify(repository, org.mockito.Mockito.never()).save(any());
        }
    }

    @Test
    void indexesDetailedEvidenceOnlyWhenItMatchesTheCompanySourceUrl() {
        RagChunkRepository repository = mock(RagChunkRepository.class);
        LlmProviderRegistry providers = providers();
        Company company = company("Short company summary.");
        List<RagChunk> saved = new ArrayList<>();
        when(repository.findByCompanyAndOwner_IdAndEmbeddingProfile(company, 41L, PROFILE))
                .thenReturn(List.of());
        doAnswer(invocation -> {
            List<RagChunk> values = new ArrayList<>();
            for (RagChunk chunk : (Iterable<RagChunk>) invocation.getArgument(0)) {
                saved.add(chunk);
                values.add(chunk);
            }
            return values;
        }).when(repository).saveAll(any(Iterable.class));
        when(providers.embed(eq(PROVIDER), anyString(), anyString(), eq(MODEL),
                anyString(), eq("RETRIEVAL_DOCUMENT"), eq(2), eq(1000)))
                .thenReturn(new double[]{1, 0});

        service(repository, providers, 100, 0.35, 5).indexCompany(company, List.of(
                new ResearchEvidence("page", "The page explains its enterprise threat detection workflow.",
                        "https://northstar.example/about", "WEBSITE", "2026-12-27T00:00:00Z"),
                new ResearchEvidence("other", "Unrelated source content.",
                        "https://other.example/", "WEBSITE", "2026-12-27T00:00:00Z")));

        assertEquals(1, saved.size());
        assertTrue(saved.getFirst().getContent().contains("enterprise threat detection workflow"));
        assertTrue(!saved.getFirst().getContent().contains("Unrelated source content"));
        assertEquals("https://northstar.example/about", saved.getFirst().getSourceUrl());
    }

    @Test
    void removesPreviouslyIndexedFactsWhenTheLatestWebsiteExtractionFailed() {
        RagChunkRepository repository = mock(RagChunkRepository.class);
        LlmProviderRegistry providers = providers();
        Company company = company("Previously extracted company facts.");
        when(company.getScrapingStatus()).thenReturn("FAILED");
        RagChunk stale = storedChunk(company, "Previously extracted company facts.", "[1.0,0.0]");
        when(repository.findByCompanyAndOwner_IdAndEmbeddingProfile(company, 41L, PROFILE))
                .thenReturn(List.of(stale));

        service(repository, providers, 100, 0.35, 5).indexCompany(company, List.of());

        verify(repository).deleteAll(List.of(stale));
        verify(providers, org.mockito.Mockito.never()).embed(anyString(), anyString(), anyString(),
                anyString(), anyString(), anyString(), eq(2), eq(1000));
    }

    @Test
    void replacesStaleChunksAndReusesEmbeddingsWhenContentIsUnchanged() {
        RagChunkRepository repository = mock(RagChunkRepository.class);
        LlmProviderRegistry providers = providers();
        List<RagChunk> stored = new ArrayList<>();
        doAnswer(invocation -> stored).when(repository)
                .findByCompanyAndOwner_IdAndEmbeddingProfile(any(), eq(41L), eq(PROFILE));
        doAnswer(invocation -> {
            stored.removeAll(invocation.getArgument(0));
            return null;
        }).when(repository).deleteAll(any(Iterable.class));
        doAnswer(invocation -> {
            List<RagChunk> saved = new ArrayList<>();
            for (RagChunk chunk : (Iterable<RagChunk>) invocation.getArgument(0)) {
                stored.removeIf(existing -> existing.getChunkHash().equals(chunk.getChunkHash()));
                stored.add(chunk);
                saved.add(chunk);
            }
            return saved;
        }).when(repository).saveAll(any(Iterable.class));
        when(providers.embed(eq(PROVIDER), anyString(), anyString(), eq(MODEL),
                anyString(), eq("RETRIEVAL_DOCUMENT"), eq(2), eq(1000)))
                .thenReturn(new double[]{1, 0});
        RagService service = service(repository, providers, 100, 0.35, 5);
        Company company = company("Northstar builds logistics software.");

        service.indexCompany(company);
        assertEquals(1, stored.size());
        String originalContentHash = stored.getFirst().getContentHash();
        service.indexCompany(company);
        assertEquals(1, stored.size());
        assertEquals(originalContentHash, stored.getFirst().getContentHash());
        verify(providers, org.mockito.Mockito.times(1)).embed(eq(PROVIDER), anyString(), anyString(),
                eq(MODEL), anyString(), eq("RETRIEVAL_DOCUMENT"), eq(2), eq(1000));

        company = company("Northstar builds analytics software.");
        service.indexCompany(company);
        assertEquals(1, stored.size());
        assertTrue(!originalContentHash.equals(stored.getFirst().getContentHash()));
        assertTrue(stored.getFirst().getContent().contains("analytics"));
        verify(providers, org.mockito.Mockito.times(2)).embed(eq(PROVIDER), anyString(), anyString(),
                eq(MODEL), anyString(), eq("RETRIEVAL_DOCUMENT"), eq(2), eq(1000));
    }

    @Test
    void filtersIrrelevantChunksAndAppliesTopKWithinTheCompanyOwnerScope() {
        RagChunkRepository repository = mock(RagChunkRepository.class);
        LlmProviderRegistry providers = providers();
        Company company = company("Northstar facts.");
        List<RagChunk> indexed = List.of(
                storedChunk(company, "managed cloud security", "[1.0,0.0]"),
                storedChunk(company, "compliance readiness", "[0.8,0.6]"),
                storedChunk(company, "unrelated retail products", "[0.0,1.0]"));
        when(repository.findByCompanyAndOwner_IdAndEmbeddingProfile(company, 41L, PROFILE))
                .thenReturn(indexed);
        when(providers.embed(eq(PROVIDER), anyString(), anyString(), eq(MODEL),
                eq("cloud security services"), eq("RETRIEVAL_QUERY"), eq(2), eq(1000)))
                .thenReturn(new double[]{1, 0});
        RagService service = service(repository, providers, 100, 0.5, 1);

        List<RagService.RagResult> results =
                service.retrieve(company, "cloud security services", 10);

        assertEquals(1, results.size());
        assertEquals("managed cloud security", results.getFirst().content());
        assertEquals(1.0, results.getFirst().score(), 0.0001);
        assertEquals(MODEL_TAG, results.getFirst().embeddingModel());
        assertEquals("source-hash", results.getFirst().contentHash());
        verify(repository).findByCompanyAndOwner_IdAndEmbeddingProfile(company, 41L, PROFILE);
    }

    @Test
    void rejectsQueryEmbeddingsWithIncompatibleDimensions() {
        RagChunkRepository repository = mock(RagChunkRepository.class);
        LlmProviderRegistry providers = providers();
        Company company = company("Northstar facts.");
        RagChunk stored = storedChunk(company, "facts", "[1.0,0.0]");
        when(repository.findByCompanyAndOwner_IdAndEmbeddingProfile(company, 41L, PROFILE))
                .thenReturn(List.of(stored));
        when(providers.embed(eq(PROVIDER), anyString(), anyString(), eq(MODEL),
                eq("query"), eq("RETRIEVAL_QUERY"), eq(2), eq(1000)))
                .thenReturn(new double[]{1});

        assertThrows(IllegalArgumentException.class,
                () -> service(repository, providers, 100, 0.35, 5).retrieve(company, "query", 5));
    }

    private RagService service(RagChunkRepository repository, LlmProviderRegistry providers,
                               int chunkSize, double threshold, int topK) {
        CompanyRepository companies = mock(CompanyRepository.class);
        Company company = company("ignored");
        when(companies.findByIdForUpdate(55L)).thenReturn(Optional.of(company));
        return new RagService(repository,
                new RagChunkPersistenceService(repository, companies), providers,
                PROVIDER, "test-key", "https://example.test",
                MODEL, 2, 1000, chunkSize, Math.min(1, chunkSize - 1), threshold, topK);
    }

    private LlmProviderRegistry providers() {
        LlmProviderRegistry providers = mock(LlmProviderRegistry.class);
        when(providers.embeddingProfile(PROVIDER, "https://example.test", MODEL, 2)).thenReturn(PROFILE);
        return providers;
    }

    private Company company(String description) {
        AppUser owner = mock(AppUser.class);
        when(owner.getId()).thenReturn(41L);
        Company company = mock(Company.class);
        when(company.getId()).thenReturn(55L);
        when(company.getOwner()).thenReturn(owner);
        when(company.getDescription()).thenReturn(description);
        when(company.getSourceUrl()).thenReturn("https://northstar.example/about");
        return company;
    }

    private RagChunk storedChunk(Company company, String content, String vectorJson) {
        RagChunk chunk = new RagChunk(company.getOwner(), company, PROFILE,
                "https://northstar.example/about", content, "chunk-hash");
        chunk.setEmbeddingJson(vectorJson);
        chunk.setContentHash("source-hash");
        chunk.setEmbeddingModel(MODEL_TAG);
        return chunk;
    }
}
