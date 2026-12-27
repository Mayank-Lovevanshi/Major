package com.major.lead_scout.service;

import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagChunk;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.RagChunkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class RagChunkPersistenceService {
    private final RagChunkRepository chunks;
    private final CompanyRepository companies;

    public RagChunkPersistenceService(RagChunkRepository chunks, CompanyRepository companies) {
        this.chunks = chunks;
        this.companies = companies;
    }

    @Transactional
    public void replace(Company company, String embeddingProfile, List<RagChunk> desired) {
        Company lockedCompany = companies.findByIdForUpdate(company.getId())
                .orElseThrow(() -> new IllegalArgumentException("Company not found for RAG indexing."));
        List<RagChunk> existing = chunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
                company, company.getOwner().getId(), embeddingProfile);
        Map<String, RagChunk> existingByHash = new LinkedHashMap<>();
        existing.forEach(chunk -> existingByHash.putIfAbsent(chunk.getChunkHash(), chunk));
        Map<String, RagChunk> desiredByHash = new LinkedHashMap<>();
        desired.forEach(chunk -> desiredByHash.putIfAbsent(chunk.getChunkHash(), chunk));
        List<RagChunk> additions = new ArrayList<>();

        List<RagChunk> obsolete = new ArrayList<>();
        Map<String, RagChunk> retainedByHash = new LinkedHashMap<>();
        for (RagChunk chunk : existing) {
            RagChunk retained = retainedByHash.putIfAbsent(chunk.getChunkHash(), chunk);
            if (retained != null || !desiredByHash.containsKey(chunk.getChunkHash())) {
                obsolete.add(chunk);
            }
        }
        if (!obsolete.isEmpty()) {
            chunks.deleteAll(obsolete);
            chunks.flush();
        }

        for (RagChunk candidate : desiredByHash.values()) {
            RagChunk stored = existingByHash.get(candidate.getChunkHash());
            if (stored == null) {
                candidate.setCompany(lockedCompany);
                additions.add(candidate);
                continue;
            }
            stored.setSourceUrl(candidate.getSourceUrl());
            stored.setContentHash(candidate.getContentHash());
            stored.setExtractedAt(candidate.getExtractedAt());
            stored.setEmbeddingModel(candidate.getEmbeddingModel());
            stored.setEmbeddingJson(candidate.getEmbeddingJson());
            stored.setContent(candidate.getContent());
        }
        if (!additions.isEmpty()) chunks.saveAll(additions);
        chunks.flush();
    }
}
