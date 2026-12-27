package com.major.lead_scout.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "search_runs")
public class SearchRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JsonIgnore
    private AppUser owner;
    @ManyToMany
    @JoinTable(name = "search_run_leads",
            joinColumns = @JoinColumn(name = "search_run_id"),
            inverseJoinColumns = @JoinColumn(name = "lead_id"))
    private Set<LeadRecord> discoveredLeads = new LinkedHashSet<>();
    @Column(nullable = false, length = 1000)
    private String criteria;
    @Column(length = 100)
    private String industry;
    @Column(length = 100)
    private String location;
    @Column(length = 200)
    private String targetUrl;
    @Column(columnDefinition = "text")
    private String qualificationContextJson;
    @Column(nullable = false, length = 30)
    private String status = "QUEUED";
    @Column(nullable = false, length = 30, columnDefinition = "varchar(30) default 'COMPLETED'")
    private String stage = "QUEUED";
    private int discoveredCount;
    @Column(columnDefinition = "integer default 0")
    private int processedCount;
    @Column(columnDefinition = "integer default 0")
    private int rejectedCount;
    @Column(columnDefinition = "integer default 0")
    private int newCompanyCount;
    @Column(columnDefinition = "integer default 0")
    private int reusedCompanyCount;
    @Column(columnDefinition = "integer default 0")
    private int researchSuccessfulCount;
    @Column(columnDefinition = "integer default 0")
    private int researchFailedCount;
    @Column(columnDefinition = "integer default 0")
    private int researchDisallowedCount;
    @Column(columnDefinition = "integer default 0")
    private int evidenceCollectedCount;
    @Column(columnDefinition = "integer default 0")
    private int qualificationSuccessfulCount;
    @Column(columnDefinition = "integer default 0")
    private int qualificationFailedCount;
    @Column(columnDefinition = "integer default 0")
    private int qualificationSkippedCount;
    @Column(columnDefinition = "integer default 0")
    private int qualificationInsufficientCount;
    @Column(columnDefinition = "integer default 0")
    private int ragSuccessfulCount;
    @Column(columnDefinition = "integer default 0")
    private int ragFailedCount;
    @Column(columnDefinition = "integer default 0")
    private int ragSkippedCount;
    @Column(columnDefinition = "integer default 0")
    private int ragQueuedCount;
    @Column(columnDefinition = "integer default 0")
    private int ragRunningCount;
    @Column(nullable = false, length = 30)
    private String ragIndexingStatus = "SKIPPED";
    private Long executionDurationMs;
    @Column(length = 2000)
    private String errorMessage;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public SearchRun() {}
    public SearchRun(AppUser owner, String criteria, String industry, String location, String targetUrl) {
        this.owner = owner;
        this.criteria = criteria;
        this.industry = industry;
        this.location = location;
        this.targetUrl = targetUrl;
    }
    public SearchRun(AppUser owner, String criteria, String industry, String location, String targetUrl,
                     String qualificationContextJson) {
        this(owner, criteria, industry, location, targetUrl);
        this.qualificationContextJson = qualificationContextJson;
    }
    public Long getId() { return id; }
    public AppUser getOwner() { return owner; }
    public Set<LeadRecord> getDiscoveredLeads() { return discoveredLeads; }
    public String getCriteria() { return criteria; }
    public String getIndustry() { return industry; }
    public String getLocation() { return location; }
    public String getTargetUrl() { return targetUrl; }
    public String getQualificationContextJson() { return qualificationContextJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }
    public int getDiscoveredCount() { return discoveredCount; }
    public void setDiscoveredCount(int discoveredCount) { this.discoveredCount = discoveredCount; }
    public int getProcessedCount() { return processedCount; }
    public void setProcessedCount(int processedCount) { this.processedCount = processedCount; }
    public int getRejectedCount() { return rejectedCount; }
    public int getNewCompanyCount() { return newCompanyCount; }
    public int getReusedCompanyCount() { return reusedCompanyCount; }
    public int getResearchSuccessfulCount() { return researchSuccessfulCount; }
    public int getResearchFailedCount() { return researchFailedCount; }
    public int getResearchDisallowedCount() { return researchDisallowedCount; }
    public int getEvidenceCollectedCount() { return evidenceCollectedCount; }
    public int getQualificationSuccessfulCount() { return qualificationSuccessfulCount; }
    public int getQualificationFailedCount() { return qualificationFailedCount; }
    public int getQualificationSkippedCount() { return qualificationSkippedCount; }
    public int getQualificationInsufficientCount() { return qualificationInsufficientCount; }
    public int getRagSuccessfulCount() { return ragSuccessfulCount; }
    public int getRagFailedCount() { return ragFailedCount; }
    public int getRagSkippedCount() { return ragSkippedCount; }
    public int getRagQueuedCount() { return ragQueuedCount; }
    public int getRagRunningCount() { return ragRunningCount; }
    public String getRagIndexingStatus() { return ragIndexingStatus; }
    public Long getExecutionDurationMs() { return executionDurationMs; }
    public void applyMetrics(PipelineMetrics metrics) {
        rejectedCount = metrics.rejectedCount();
        newCompanyCount = metrics.newCompanyCount();
        reusedCompanyCount = metrics.reusedCompanyCount();
        researchSuccessfulCount = metrics.researchSuccessfulCount();
        researchFailedCount = metrics.researchFailedCount();
        researchDisallowedCount = metrics.researchDisallowedCount();
        evidenceCollectedCount = metrics.evidenceCollectedCount();
        qualificationSuccessfulCount = metrics.qualificationSuccessfulCount();
        qualificationFailedCount = metrics.qualificationFailedCount();
        qualificationSkippedCount = metrics.qualificationSkippedCount();
        qualificationInsufficientCount = metrics.qualificationInsufficientCount();
        ragSuccessfulCount = metrics.ragSuccessfulCount();
        ragFailedCount = metrics.ragFailedCount();
        ragSkippedCount = metrics.ragSkippedCount();
        ragQueuedCount = metrics.ragQueuedCount();
        ragRunningCount = metrics.ragRunningCount();
        executionDurationMs = metrics.executionDurationMs();
    }
    public void applyRagMetrics(int successful, int failed, int skipped, int queued, int running,
                                String indexingStatus) {
        ragSuccessfulCount = successful;
        ragFailedCount = failed;
        ragSkippedCount = skipped;
        ragQueuedCount = queued;
        ragRunningCount = running;
        ragIndexingStatus = indexingStatus;
    }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
}
