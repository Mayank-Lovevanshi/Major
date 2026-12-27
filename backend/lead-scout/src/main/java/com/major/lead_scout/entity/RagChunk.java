package com.major.lead_scout.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "rag_chunks", indexes = {
        @Index(name = "idx_rag_company", columnList = "company_id"),
        @Index(name = "idx_rag_owner", columnList = "owner_id")
}, uniqueConstraints = @UniqueConstraint(name = "uk_rag_company_profile_hash",
        columnNames = {"company_id", "embedding_profile", "chunk_hash"}))
public class RagChunk {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JsonIgnore
    private AppUser owner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JsonIgnore
    private Company company;
    @Column(nullable = false, length = 1000)
    private String sourceUrl;
    @Column(nullable = false, length = 8000)
    private String content;
    @Column(length = 64)
    private String embeddingProfile;
    @Column(length = 64)
    private String chunkHash;
    @Column(length = 64)
    private String contentHash;
    private Instant extractedAt;
    @Column(length = 300)
    private String embeddingModel;
    @Column(columnDefinition = "MEDIUMTEXT")
    private String embeddingJson;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected RagChunk() {}

    public RagChunk(AppUser owner, Company company, String embeddingProfile,
                    String sourceUrl, String content, String chunkHash) {
        this.owner = owner;
        this.company = company;
        this.embeddingProfile = embeddingProfile;
        this.sourceUrl = sourceUrl;
        this.content = content;
        this.chunkHash = chunkHash;
    }

    public Long getId() { return id; }
    public Company getCompany() { return company; }
    public void setCompany(Company company) { this.company = company; }
    public String getEmbeddingProfile() { return embeddingProfile; }
    public String getSourceUrl() { return sourceUrl; }
    public String getContent() { return content; }
    public String getChunkHash() { return chunkHash; }
    public String getContentHash() { return contentHash; }
    public Instant getExtractedAt() { return extractedAt; }
    public String getEmbeddingModel() { return embeddingModel; }
    public String getEmbeddingJson() { return embeddingJson; }
    public void setEmbeddingJson(String embeddingJson) { this.embeddingJson = embeddingJson; }
    public void setContent(String content) { this.content = content; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public void setExtractedAt(Instant extractedAt) { this.extractedAt = extractedAt; }
    public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public Instant getCreatedAt() { return createdAt; }
}
