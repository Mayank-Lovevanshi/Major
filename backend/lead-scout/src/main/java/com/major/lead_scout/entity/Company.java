package com.major.lead_scout.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "companies",
        indexes = @Index(name = "idx_company_domain", columnList = "domain"),
        uniqueConstraints = @UniqueConstraint(name = "uk_company_owner_domain",
                columnNames = {"owner_id", "domain"}))
public class Company {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JsonIgnore
    private AppUser owner;
    @Column(nullable = false)
    private String name;
    @Column(length = 500)
    private String domain;
    @Column(length = 100)
    private String industry;
    @Column(length = 200)
    private String location;
    @Column(length = 4000)
    private String description;
    @Column(length = 4000)
    private String services;
    @Column(length = 1000)
    private String sourceUrl;
    @Column(length = 30)
    private String scrapingStatus;
    @Column(length = 1000)
    private String scrapingError;
    private Instant scrapedAt;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Company() {}
    public Company(AppUser owner, String name, String domain) {
        this.owner = owner;
        this.name = name;
        this.domain = normalizeDomain(domain);
    }
    public static String normalizeDomain(String domain) {
        if (domain == null) return null;
        String normalized = domain.trim().toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.startsWith("www.") ? normalized.substring(4) : normalized;
    }
    public Long getId() { return id; }
    public AppUser getOwner() { return owner; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDomain() { return domain; }
    public void setDomain(String domain) { this.domain = normalizeDomain(domain); }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getServices() { return services; }
    public void setServices(String services) { this.services = services; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getScrapingStatus() { return scrapingStatus; }
    public String getScrapingError() { return scrapingError; }
    public Instant getScrapedAt() { return scrapedAt; }
    public void setScrapeResult(String status, String error) {
        this.scrapingStatus = status;
        this.scrapingError = error == null ? null : error.substring(0, Math.min(error.length(), 1000));
        this.scrapedAt = Instant.now();
    }
    public Instant getCreatedAt() { return createdAt; }
}
