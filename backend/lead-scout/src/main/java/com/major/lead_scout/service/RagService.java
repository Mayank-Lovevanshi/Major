package com.major.lead_scout.service;

import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagChunk;
import com.major.lead_scout.repository.RagChunkRepository;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RagService {
    private static final Logger logger = LoggerFactory.getLogger(RagService.class);
    private final RagChunkRepository chunks;
    private final RagChunkPersistenceService chunkPersistence;
    private final LlmProviderRegistry llmProviders;
    private final String provider;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final int dimensions;
    private final int timeoutMs;
    private final int retrievalLimit;
    private final double similarityThreshold;
    private final RagChunker chunker;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public RagService(RagChunkRepository chunks, RagChunkPersistenceService chunkPersistence,
                      LlmProviderRegistry llmProviders,
                      @Value("${leadscout.embedding.provider:${leadscout.llm.provider:openai-compatible}}") String provider,
                      @Value("${leadscout.embedding.api-key:${leadscout.llm.api-key:}}") String apiKey,
                      @Value("${leadscout.embedding.base-url:}") String baseUrl,
                      @Value("${leadscout.embedding.model:}") String model,
                      @Value("${leadscout.embedding.dimensions:0}") int dimensions,
                      @Value("${leadscout.research.timeout-ms:8000}") int timeoutMs,
                      @Value("${leadscout.rag.chunk-max-tokens:120}") int chunkMaxTokens,
                      @Value("${leadscout.rag.chunk-overlap-tokens:20}") int chunkOverlapTokens,
                      @Value("${leadscout.rag.similarity-threshold:0.35}") double similarityThreshold,
                      @Value("${leadscout.rag.top-k:5}") int retrievalLimit) {
        if (dimensions < 0 || timeoutMs < 1 || retrievalLimit < 1
                || !Double.isFinite(similarityThreshold)
                || similarityThreshold < -1 || similarityThreshold > 1) {
            throw new IllegalArgumentException("RAG retrieval settings are invalid.");
        }
        this.chunks = chunks;
        this.chunkPersistence = chunkPersistence;
        this.llmProviders = llmProviders;
        this.provider = provider;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.model = model;
        this.dimensions = dimensions;
        this.timeoutMs = timeoutMs;
        this.retrievalLimit = retrievalLimit;
        this.similarityThreshold = similarityThreshold;
        this.chunker = new RagChunker(chunkMaxTokens, chunkOverlapTokens);
    }

    public boolean isEnabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String embeddingProfile(Company company) {
        return llmProviders.embeddingProfile(provider, baseUrl, model, dimensions);
    }

    public void indexCompany(Company company) {
        indexCompany(company, List.of());
    }

    public void indexCompany(Company company, List<ResearchEvidence> evidence) {
        if (!isEnabled()) return;
        String content = sourceContent(company, evidence);
        String profile = llmProviders.embeddingProfile(provider, baseUrl, model, dimensions);
        if (content.isBlank()) {
            chunkPersistence.replace(company, profile, List.of());
            return;
        }

        String modelTag = embeddingModelTag();
        String sourceHash = sha256(content);
        Instant extractedAt = company.getScrapedAt() == null ? Instant.now() : company.getScrapedAt();
        String sourceUrl = company.getSourceUrl() == null ? "" : company.getSourceUrl();
        List<String> contentChunks = chunker.chunk(content).stream().distinct().toList();
        List<RagChunk> existing = chunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
                company, company.getOwner().getId(), profile);
        Map<String, RagChunk> existingByHash = new LinkedHashMap<>();
        for (RagChunk existingChunk : existing) {
            existingByHash.putIfAbsent(existingChunk.getChunkHash(), existingChunk);
        }

        Map<String, String> desired = new LinkedHashMap<>();
        for (String chunkContent : contentChunks) desired.put(sha256(chunkContent), chunkContent);
        List<RagChunk> current = new ArrayList<>();
        for (Map.Entry<String, String> entry : desired.entrySet()) {
            RagChunk chunk = existingByHash.get(entry.getKey());
            if (chunk == null || !canReuseEmbedding(chunk, modelTag)) {
                chunk = new RagChunk(company.getOwner(), company, profile, sourceUrl,
                        entry.getValue(), entry.getKey());
                chunk.setEmbeddingJson(jsonMapper.writeValueAsString(
                        checkedEmbedding(entry.getValue(), "RETRIEVAL_DOCUMENT")));
            } else {
                chunk.setSourceUrl(sourceUrl);
                chunk.setContentHash(sourceHash);
                chunk.setExtractedAt(extractedAt);
                chunk.setEmbeddingModel(modelTag);
            }
            chunk.setContentHash(sourceHash);
            chunk.setExtractedAt(extractedAt);
            chunk.setEmbeddingModel(modelTag);
            current.add(chunk);
        }
        chunkPersistence.replace(company, profile, current);
    }

    public List<RagResult> retrieve(Company company, String query, int limit) {
        if (!isEnabled()) {
            throw new IllegalStateException(
                    "Embeddings are not configured. Set EMBEDDING_API_KEY or LLM_API_KEY.");
        }
        if (query == null || query.isBlank() || limit <= 0) return List.of();

        String profile = llmProviders.embeddingProfile(provider, baseUrl, model, dimensions);
        String modelTag = embeddingModelTag();
        List<RagChunk> companyChunks = chunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
                        company, company.getOwner().getId(), profile).stream()
                .filter(chunk -> chunk.getEmbeddingJson() != null
                        && modelTag.equals(chunk.getEmbeddingModel()))
                .toList();
        if (companyChunks.isEmpty()) return List.of();

        double[] queryEmbedding = checkedEmbedding(query, "RETRIEVAL_QUERY");
        List<RagResult> ranked = new ArrayList<>();
        for (RagChunk chunk : companyChunks) {
            try {
                double[] vector = storedVector(chunk.getEmbeddingJson(), queryEmbedding.length);
                double score = cosineSimilarity(queryEmbedding, vector);
                if (score >= similarityThreshold) {
                    ranked.add(new RagResult(score, chunk.getContent(), chunk.getSourceUrl(),
                            chunk.getContentHash(), chunk.getExtractedAt(), chunk.getEmbeddingModel()));
                }
            } catch (IllegalArgumentException exception) {
                logger.warn("Skipping invalid RAG embedding for chunk {}", chunk.getId(), exception);
            }
        }
        ranked.sort((left, right) -> Double.compare(right.score(), left.score()));
        int resultLimit = Math.min(limit, retrievalLimit);
        return ranked.size() <= resultLimit ? List.copyOf(ranked)
                : List.copyOf(ranked.subList(0, resultLimit));
    }

    private String sourceContent(Company company, List<ResearchEvidence> evidence) {
        StringBuilder content = new StringBuilder();
        boolean companySnapshotFresh = company.getScrapingStatus() == null
                || "SUCCESS".equals(company.getScrapingStatus());
        if (companySnapshotFresh) {
            if (company.getDescription() != null && !company.getDescription().isBlank()) {
                content.append("Description\n").append(company.getDescription().trim());
            }
            if (company.getServices() != null && !company.getServices().isBlank()) {
                if (!content.isEmpty()) content.append("\n\n");
                content.append("Services\n").append(company.getServices().trim());
            }
        }
        String sourceUrl = company.getSourceUrl();
        List<String> websiteEvidence = evidence == null ? List.of() : evidence.stream()
                .filter(item -> !ResearchEvidence.isExtractionFailure(item.content()))
                .filter(item -> sourceUrl != null && sourceUrl.equals(item.sourceUrl()))
                .map(ResearchEvidence::content)
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .toList();
        if (!websiteEvidence.isEmpty()) {
            if (!content.isEmpty()) content.append("\n\n");
            content.append("Website evidence\n").append(String.join("\n\n", websiteEvidence));
        }
        return content.toString();
    }

    private double[] checkedEmbedding(String input, String taskType) {
        double[] vector = llmProviders.embed(provider, apiKey, baseUrl, model, input,
                taskType, dimensions, timeoutMs);
        validateVector(vector, dimensions, "Embedding provider returned an invalid vector");
        return vector;
    }

    private boolean canReuseEmbedding(RagChunk chunk, String expectedModel) {
        if (chunk.getEmbeddingJson() == null || !expectedModel.equals(chunk.getEmbeddingModel())) return false;
        try {
            storedVector(chunk.getEmbeddingJson(), dimensions);
            return true;
        } catch (IllegalArgumentException exception) {
            logger.warn("Re-embedding invalid stored RAG vector for chunk {}", chunk.getId());
            return false;
        }
    }

    private double[] storedVector(String embeddingJson, int expectedDimensions) {
        try {
            JsonNode node = jsonMapper.readTree(embeddingJson);
            if (node == null || !node.isArray()) {
                throw new IllegalArgumentException("Stored embedding is not a vector.");
            }
            double[] vector = new double[node.size()];
            for (int i = 0; i < node.size(); i++) {
                if (!node.get(i).isNumber()) {
                    throw new IllegalArgumentException("Stored embedding contains a non-numeric value.");
                }
                vector[i] = node.get(i).doubleValue();
            }
            validateVector(vector, expectedDimensions, "Stored embedding is invalid");
            return vector;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Stored embedding is not valid JSON.", exception);
        }
    }

    private void validateVector(double[] vector, int expectedDimensions, String message) {
        if (vector == null || vector.length == 0
                || (expectedDimensions > 0 && vector.length != expectedDimensions)) {
            throw new IllegalArgumentException(message + ": vector dimensions are incompatible.");
        }
        double norm = 0;
        for (double value : vector) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException(message + ": vector contains a non-finite value.");
            }
            norm = Math.hypot(norm, value);
        }
        if (!Double.isFinite(norm) || norm == 0) {
            throw new IllegalArgumentException(message + ": vector norm must be finite and non-zero.");
        }
    }

    private String embeddingModelTag() {
        return provider + ":" + (model == null ? "" : model.trim()) + ":" + dimensions;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not hash RAG content", exception);
        }
    }

    private double cosineSimilarity(double[] left, double[] right) {
        if (left.length != right.length) return -1;
        double leftNorm = 0, rightNorm = 0;
        for (int i = 0; i < left.length; i++) {
            leftNorm = Math.hypot(leftNorm, left[i]);
            rightNorm = Math.hypot(rightNorm, right[i]);
        }
        double dot = 0;
        for (int i = 0; i < left.length; i++) {
            dot += (left[i] / leftNorm) * (right[i] / rightNorm);
        }
        return dot;
    }

    public record RagResult(double score, String content, String sourceUrl, String contentHash,
                            Instant extractedAt, String embeddingModel) {}
}
