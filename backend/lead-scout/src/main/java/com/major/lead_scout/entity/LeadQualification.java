package com.major.lead_scout.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "lead_qualifications",
        indexes = @Index(name = "idx_qualification_lead_created", columnList = "lead_id, created_at"))
public class LeadQualification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private LeadRecord lead;
    @Column(nullable = false, length = 30)
    private String status;
    private Integer score;
    @Column(length = 20)
    private String category;
    private Integer confidenceScore;
    @Column(length = 40, nullable = false)
    private String scoringModelVersion;
    @Column(length = 2000)
    private String summary;
    @Column(length = 300)
    private String verifiedIndustry;
    @Column(length = 300)
    private String verifiedLocation;
    @Column(columnDefinition = "text")
    private String contextJson;
    @Column(columnDefinition = "text")
    private String evidenceJson;
    @Column(columnDefinition = "text")
    private String breakdownJson;
    @Column(columnDefinition = "text")
    private String criteriaAssessmentJson;
    @Column(columnDefinition = "text")
    private String missingInformationJson;
    @Column(length = 2000)
    private String failureReason;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    private Instant completedAt;

    public LeadQualification() {}

    public LeadQualification(LeadRecord lead, String status, String scoringModelVersion,
                             String contextJson, String evidenceJson) {
        this.lead = lead;
        this.status = status;
        this.scoringModelVersion = scoringModelVersion;
        this.contextJson = contextJson;
        this.evidenceJson = evidenceJson;
    }

    public Long getId() { return id; }
    public LeadRecord getLead() { return lead; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Integer getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(Integer confidenceScore) { this.confidenceScore = confidenceScore; }
    public String getScoringModelVersion() { return scoringModelVersion; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getVerifiedIndustry() { return verifiedIndustry; }
    public void setVerifiedIndustry(String verifiedIndustry) { this.verifiedIndustry = verifiedIndustry; }
    public String getVerifiedLocation() { return verifiedLocation; }
    public void setVerifiedLocation(String verifiedLocation) { this.verifiedLocation = verifiedLocation; }
    public String getContextJson() { return contextJson; }
    public String getEvidenceJson() { return evidenceJson; }
    public String getBreakdownJson() { return breakdownJson; }
    public void setBreakdownJson(String breakdownJson) { this.breakdownJson = breakdownJson; }
    public String getCriteriaAssessmentJson() { return criteriaAssessmentJson; }
    public void setCriteriaAssessmentJson(String criteriaAssessmentJson) {
        this.criteriaAssessmentJson = criteriaAssessmentJson;
    }
    public String getMissingInformationJson() { return missingInformationJson; }
    public void setMissingInformationJson(String missingInformationJson) {
        this.missingInformationJson = missingInformationJson;
    }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
