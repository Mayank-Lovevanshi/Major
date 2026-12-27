package com.major.lead_scout.entity;

public record PipelineMetrics(
        int rejectedCount,
        int newCompanyCount,
        int reusedCompanyCount,
        int researchSuccessfulCount,
        int researchFailedCount,
        int researchDisallowedCount,
        int evidenceCollectedCount,
        int qualificationSuccessfulCount,
        int qualificationFailedCount,
        int qualificationSkippedCount,
        int qualificationInsufficientCount,
        int ragSuccessfulCount,
        int ragFailedCount,
        int ragSkippedCount,
        int ragQueuedCount,
        int ragRunningCount,
        long executionDurationMs) {}
