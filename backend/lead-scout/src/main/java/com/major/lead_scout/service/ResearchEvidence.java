package com.major.lead_scout.service;

public record ResearchEvidence(String id, String content, String sourceUrl,
                               String sourceType, String observedAt) {
    public static boolean isExtractionFailure(String value) {
        if (value == null) return false;
        String normalized = value.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.startsWith("public extraction unavailable")
                || normalized.startsWith("website extraction failed");
    }

    public static boolean isSourceOnlyPlaceholder(String value) {
        return value != null && value.trim().toLowerCase(java.util.Locale.ROOT).startsWith("verified source:");
    }
}
