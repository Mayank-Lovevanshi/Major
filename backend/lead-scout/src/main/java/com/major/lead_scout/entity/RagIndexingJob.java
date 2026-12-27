package com.major.lead_scout.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "rag_indexing_jobs",
        uniqueConstraints = @UniqueConstraint(name = "uk_rag_job_company_profile",
                columnNames = {"company_id", "embedding_profile"}),
        indexes = @Index(name = "idx_rag_job_status_next_attempt", columnList = "status, next_attempt_at"))
public class RagIndexingJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private AppUser owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Company company;

    @Column(name = "pipeline_run_id")
    private Long pipelineRunId;

    @Column(name = "embedding_profile", nullable = false, length = 64)
    private String embeddingProfile;

    @Column(name = "source_fingerprint", nullable = false, length = 64)
    private String sourceFingerprint;

    @Column(name = "evidence_json", columnDefinition = "MEDIUMTEXT")
    private String evidenceJson;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected RagIndexingJob() {}

    public RagIndexingJob(AppUser owner, Company company, Long pipelineRunId,
                          String embeddingProfile, String sourceFingerprint, String evidenceJson) {
        this.owner = owner;
        this.company = company;
        this.pipelineRunId = pipelineRunId;
        this.embeddingProfile = embeddingProfile;
        this.sourceFingerprint = sourceFingerprint;
        this.evidenceJson = evidenceJson;
    }

    public Long getId() { return id; }
    public AppUser getOwner() { return owner; }
    public Company getCompany() { return company; }
    public Long getPipelineRunId() { return pipelineRunId; }
    public String getEmbeddingProfile() { return embeddingProfile; }
    public String getSourceFingerprint() { return sourceFingerprint; }
    public String getEvidenceJson() { return evidenceJson; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setPipelineRunId(Long pipelineRunId) { this.pipelineRunId = pipelineRunId; }
    public void setSourceFingerprint(String sourceFingerprint) { this.sourceFingerprint = sourceFingerprint; }
    public void setEvidenceJson(String evidenceJson) { this.evidenceJson = evidenceJson; }
    public void setStatus(String status) { this.status = status; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public void setNextAttemptAt(Instant nextAttemptAt) { this.nextAttemptAt = nextAttemptAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
