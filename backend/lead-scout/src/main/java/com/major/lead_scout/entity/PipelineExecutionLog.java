package com.major.lead_scout.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "pipeline_execution_logs", indexes = {
        @Index(name = "idx_pipeline_log_run_created", columnList = "run_id, created_at, id"),
        @Index(name = "idx_pipeline_log_run_level", columnList = "run_id, level")
})
public class PipelineExecutionLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id", nullable = false)
    private Long runId;

    @Column(name = "company_id")
    private Long companyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PipelineStage stage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PipelineLogLevel level;

    @Column(nullable = false, length = 2000)
    private String message;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PipelineExecutionLog() {}

    public PipelineExecutionLog(Long runId, Long companyId, PipelineStage stage,
                                PipelineLogLevel level, String message, Long durationMs) {
        this.runId = runId;
        this.companyId = companyId;
        this.stage = stage;
        this.level = level;
        this.message = message;
        this.durationMs = durationMs;
    }

    public Long getId() { return id; }
    public Long getRunId() { return runId; }
    public Long getCompanyId() { return companyId; }
    public PipelineStage getStage() { return stage; }
    public PipelineLogLevel getLevel() { return level; }
    public String getMessage() { return message; }
    public Long getDurationMs() { return durationMs; }
    public Instant getCreatedAt() { return createdAt; }
}
