package com.major.lead_scout.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "leads",
        indexes = {@Index(name = "idx_lead_owner", columnList = "owner_id"),
                @Index(name = "idx_lead_score", columnList = "score")},
        uniqueConstraints = @UniqueConstraint(name = "uk_lead_owner_company",
                columnNames = {"owner_id", "company_id"}))
public class LeadRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JsonIgnore
    private AppUser owner;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JsonIgnore
    private Company company;
    @Column(nullable = false)
    private Integer score;
    @Column(length = 20, nullable = false)
    private String category;
    @Column(length = 40, nullable = false, columnDefinition = "varchar(40) default 'LEGACY'")
    private String scoringModelVersion = "LEGACY";
    @OneToMany(mappedBy = "lead", fetch = FetchType.LAZY)
    @OrderBy("createdAt DESC, id DESC")
    @JsonIgnore
    private List<LeadQualification> qualifications = new ArrayList<>();
    @Column(length = 100)
    private String status = "NEW";
    @Column(length = 4000)
    private String evidence;
    @Column(length = 4000)
    private String insights;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public LeadRecord() {}
    public LeadRecord(AppUser owner, Company company, int score, String category) {
        this.owner = owner;
        this.company = company;
        this.score = score;
        this.category = category;
    }
    public Long getId() { return id; }
    public AppUser getOwner() { return owner; }
    public Company getCompany() { return company; }
    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getScoringModelVersion() { return scoringModelVersion; }
    public void setScoringModelVersion(String scoringModelVersion) { this.scoringModelVersion = scoringModelVersion; }
    public List<LeadQualification> getQualifications() { return qualifications; }
    public LeadQualification getLatestQualification() {
        return qualifications.isEmpty() ? null : qualifications.getFirst();
    }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; this.updatedAt = Instant.now(); }
    public String getEvidence() { return evidence; }
    public void setEvidence(String evidence) { this.evidence = evidence; }
    public String getInsights() { return insights; }
    public void setInsights(String insights) { this.insights = insights; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
