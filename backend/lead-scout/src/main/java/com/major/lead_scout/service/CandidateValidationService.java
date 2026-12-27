package com.major.lead_scout.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.IDN;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CandidateValidationService {
    private static final Set<String> GENERIC_QUERY_WORDS = Set.of(
            "company", "companies", "business", "businesses", "firm", "firms", "organization",
            "organizations", "the", "and", "for", "with", "from", "near", "best", "top");
    private final Set<String> excludedDomains;

    public CandidateValidationService(
            @Value("${leadscout.search.excluded-domains:scribd.com,glassdoor.co.in,instagram.com,slideshare.net,linkedin.com}")
            String excludedDomains) {
        this.excludedDomains = Arrays.stream(excludedDomains.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(CandidateValidationService::normalizeDomain)
                .collect(Collectors.toUnmodifiableSet());
    }

    public ValidationResult validate(String title, String url, String snippet, String query) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (RuntimeException exception) {
            return rejected(null, "Search result URL is invalid.");
        }
        if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()))) {
            return rejected(null, "Search result is not an HTTP(S) website.");
        }
        String domain = normalizeDomain(uri.getHost());
        if (excludedDomains.stream().anyMatch(excluded ->
                domain.equals(excluded) || domain.endsWith("." + excluded))) {
            return rejected(domain, "Domain is configured as a directory or social platform.");
        }
        if (title == null || title.isBlank()) return rejected(domain, "Search result has no title.");

        Set<String> queryTerms = relevantTerms(query);
        if (!queryTerms.isEmpty()) {
            String searchableText = (title + " " + (snippet == null ? "" : snippet))
                    .toLowerCase(Locale.ROOT);
            boolean relevant = queryTerms.stream()
                    .anyMatch(term -> Pattern.compile("(?<![a-z0-9])" + Pattern.quote(term)
                            + "(?![a-z0-9])").matcher(searchableText).find());
            if (!relevant) return rejected(domain, "Title and snippet do not match the requested search.");
        }
        return new ValidationResult(true, domain, null);
    }

    private Set<String> relevantTerms(String query) {
        if (query == null || query.isBlank()) return Set.of();
        return Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(term -> term.length() >= 4 && !GENERIC_QUERY_WORDS.contains(term))
                .collect(Collectors.toUnmodifiableSet());
    }

    private static String normalizeDomain(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.startsWith("www.")) normalized = normalized.substring(4);
        try {
            return IDN.toASCII(normalized).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException exception) {
            return normalized;
        }
    }

    private ValidationResult rejected(String domain, String reason) {
        return new ValidationResult(false, domain, reason);
    }

    public record ValidationResult(boolean accepted, String normalizedDomain, String rejectionReason) {}
}
