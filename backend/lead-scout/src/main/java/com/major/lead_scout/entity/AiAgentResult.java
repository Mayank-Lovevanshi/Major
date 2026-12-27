package com.major.lead_scout.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "ai_agent_results",
        uniqueConstraints = @UniqueConstraint(name = "uk_ai_result_version",
                columnNames = {"lead_id", "result_type", "result_version"}))
public class AiAgentResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private AppUser owner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private LeadRecord lead;
    @Column(name = "result_type", nullable = false, length = 32)
    private String resultType;
    @Column(name = "result_version", nullable = false)
    private int version;
    @Column(nullable = false, length = 40)
    private String promptVersion;
    @Column(length = 200)
    private String model;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String resultJson;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected AiAgentResult() {}

    public AiAgentResult(AppUser owner, LeadRecord lead, String resultType, int version,
                         String promptVersion, String model, String resultJson) {
        this.owner = owner;
        this.lead = lead;
        this.resultType = resultType;
        this.version = version;
        this.promptVersion = promptVersion;
        this.model = model;
        this.resultJson = resultJson;
    }

    public String getResultJson() { return resultJson; }
    public int getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
