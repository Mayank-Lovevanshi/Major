package com.major.lead_scout.repository;

import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RagChunkRepository extends JpaRepository<RagChunk, Long> {
    List<RagChunk> findByCompanyAndOwner_IdAndEmbeddingProfile(
            Company company, Long ownerId, String embeddingProfile);
}
