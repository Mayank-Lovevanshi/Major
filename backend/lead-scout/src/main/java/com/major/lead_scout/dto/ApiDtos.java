package com.major.lead_scout.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;

public class ApiDtos {
    public record RegisterRequest(
            @NotBlank @Size(max = 200) String fullName,
            @Email @NotBlank String email,
            @Size(min = 8, max = 100) String password) {}
    public record LoginRequest(@Email @NotBlank String email,
                               @NotBlank String password) {}
    public record AuthResponse(String token, UserResponse user) {}
    public record UserResponse(Long id, String fullName, String email, String role) {}
    public record SearchRequest(
            @NotBlank @Size(max = 500) String query,
            @Size(max = 100) String industry,
            @Size(max = 100) String location,
            @Size(max = 200) String targetUrl,
            @Valid QualificationContext qualificationContext) {
        public SearchRequest(String query, String industry, String location, String targetUrl) {
            this(query, industry, location, targetUrl, null);
        }
    }
    public record QualificationContext(
            @Size(max = 2000) String productOrServiceDescription,
            @Size(max = 20) List<@Size(max = 100) String> targetIndustries,
            @Size(max = 20) List<@Size(max = 100) String> targetLocations,
            @Size(max = 300) String idealCompanySize,
            @Size(max = 2000) String idealCustomerProfile,
            @Size(max = 20) List<@Size(max = 500) String> targetBusinessProblems,
            @Size(max = 20) List<@Size(max = 500) String> mandatoryCriteria,
            @Size(max = 20) List<@Size(max = 500) String> optionalCriteria) {}
    public record QualificationEvidenceResponse(String quote, String sourceUrl, String sourceType) {}
    public record QualificationDimensionResponse(String key, int points, int maximumPoints,
                                                 String explanation,
                                                 List<QualificationEvidenceResponse> evidence) {}
    public record SearchResponse(Long searchId, int discoveredCount, String status, List<LeadResponse> leads) {}
    public record LeadPageResponse(List<LeadResponse> content, int page, int size,
                                   long totalElements, int totalPages) {}
    public record PipelineRunResponse(Long runId, String status, String stage, int discoveredCount,
                                     int processedCount, String errorMessage, Instant createdAt,
                                     List<LeadResponse> leads, PipelineMetricsResponse metrics) {}
    public record PipelineRunSummaryResponse(Long runId, String status, String stage,
                                             int discoveredCount, int processedCount,
                                             int successfulCount, int failedCount,
                                             String errorMessage, Instant createdAt,
                                             PipelineMetricsResponse metrics) {}
    public record PipelineMetricsResponse(Long executionDurationMs, int rejectedCount,
                                          int newCompanyCount, int reusedCompanyCount,
                                          int researchSuccessfulCount, int researchFailedCount,
                                          int researchDisallowedCount, int evidenceCollectedCount,
                                          int qualificationSuccessfulCount, int qualificationFailedCount,
                                          int qualificationSkippedCount, int qualificationInsufficientCount,
                                          int ragSuccessfulCount, int ragFailedCount, int ragSkippedCount,
                                          int ragQueuedCount, int ragRunningCount, String ragIndexingStatus) {
        public PipelineMetricsResponse(Long executionDurationMs, int rejectedCount,
                                       int newCompanyCount, int reusedCompanyCount,
                                       int researchSuccessfulCount, int researchFailedCount,
                                       int researchDisallowedCount, int evidenceCollectedCount,
                                       int qualificationSuccessfulCount, int qualificationFailedCount,
                                       int qualificationSkippedCount, int qualificationInsufficientCount,
                                       int ragSuccessfulCount, int ragFailedCount, int ragSkippedCount,
                                       int ragQueuedCount) {
            this(executionDurationMs, rejectedCount, newCompanyCount, reusedCompanyCount,
                    researchSuccessfulCount, researchFailedCount, researchDisallowedCount,
                    evidenceCollectedCount, qualificationSuccessfulCount, qualificationFailedCount,
                    qualificationSkippedCount, qualificationInsufficientCount, ragSuccessfulCount,
                    ragFailedCount, ragSkippedCount, ragQueuedCount, 0, ragStatus(ragSuccessfulCount,
                            ragFailedCount, ragSkippedCount, ragQueuedCount));
        }

        private static String ragStatus(int successful, int failed, int skipped, int queued) {
            if (successful + failed + queued + skipped == 0) return "SKIPPED";
            if (queued > 0) return "PENDING";
            if (failed > 0 && successful > 0) return "PARTIALLY_COMPLETED";
            if (failed > 0) return "FAILED";
            if (successful > 0) return "COMPLETED";
            return "SKIPPED";
        }
    }
    public record RagIndexingStatusResponse(Long jobId, Long pipelineRunId, Long companyId,
                                            String domain, String status, int attempts,
                                            String lastError, Instant createdAt, Instant updatedAt) {}
    public record PipelineExecutionLogResponse(Long id, Long runId, Long companyId, String stage,
                                               String level, String message, Long durationMs,
                                               Instant createdAt) {}
    public record LeadResponse(Long id, String companyName, String domain, String industry,
                               String location, Integer score, String category, String status,
                               String description, String evidence, String insights,
                               String sourceUrl, String scrapingStatus, String scrapingError, Instant scrapedAt,
                               OutreachResponse outreach,
                               String qualificationStatus, Integer legacyScore, String legacyCategory,
                               String scoringModelVersion, Integer confidenceScore,
                               String qualificationSummary, List<String> missingInformation,
                               List<QualificationDimensionResponse> scoringBreakdown,
                               QualificationContext qualificationContext, Instant lastQualifiedAt,
                               String qualificationFailureReason) {}
    public record OutreachResponse(Long id, String subject, String body, String status) {}
    public record StatusRequest(@NotBlank @Size(max = 30) String status) {}
    public record DashboardCompanyResponse(Long id, String name, String domain, String industry,
                                           String location, String description, String services,
                                           String sourceUrl, Instant createdAt) {}
    public record DashboardLeadResponse(Long id, DashboardCompanyResponse company, Integer score,
                                        String category, String status, String evidence, String insights,
                                        Instant createdAt, Instant updatedAt) {}
    public record SearchRunResponse(Long id, String criteria, String status, int discoveredCount,
                                    Instant createdAt) {}
    public record AgentExecutionResponse(Long id, String agentName, String status, Long leadId,
                                         String message, Instant startedAt, Instant completedAt) {}
}
