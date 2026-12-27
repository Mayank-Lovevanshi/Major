package com.major.lead_scout.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CompanySearchService {
    private final String serperApiKey;
    private final int timeoutMs;
    private final int maxResults;
    private final int maxAttempts;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public CompanySearchService(@Value("${leadscout.search.serper-api-key:}") String serperApiKey,
                                @Value("${leadscout.research.timeout-ms:8000}") int timeoutMs,
                                @Value("${leadscout.search.max-results:10}") int maxResults) {
        this(serperApiKey, timeoutMs, maxResults, 2);
    }

    @Autowired
    public CompanySearchService(@Value("${leadscout.search.serper-api-key:}") String serperApiKey,
                                @Value("${leadscout.research.timeout-ms:8000}") int timeoutMs,
                                @Value("${leadscout.search.max-results:10}") int maxResults,
                                @Value("${leadscout.search.max-attempts:2}") int maxAttempts) {
        if (timeoutMs < 1 || maxResults < 1 || maxAttempts < 1) {
            throw new IllegalArgumentException("Search timeout, result limit, and retry limit must be positive.");
        }
        this.serperApiKey = serperApiKey;
        this.timeoutMs = timeoutMs;
        this.maxResults = Math.min(maxResults, 20);
        this.maxAttempts = Math.min(maxAttempts, 3);
    }

    public List<DiscoveryResult> search(String criteria, String industry, String location) {
        if (serperApiKey == null || serperApiKey.isBlank()) {
            throw new IllegalStateException(
                    "Live discovery is not configured. Set SERPER_API_KEY in the backend environment.");
        }
        StringBuilder query = new StringBuilder(criteria == null ? "" : criteria.trim());
        if (industry != null && !industry.isBlank()) query.append(" ").append(industry.trim());
        if (location != null && !location.isBlank()) query.append(" ").append(location.trim());

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("q", query.toString().trim());
        requestBody.put("num", maxResults);

        Exception lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("https://google.serper.dev/search"))
                        .timeout(Duration.ofMillis(timeoutMs))
                        .header("X-API-KEY", serperApiKey)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(requestBody)))
                        .build();
                HttpResponse<String> response = HttpClient.newHttpClient()
                        .send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 401 || response.statusCode() == 403) {
                    throw new IllegalStateException("Serper rejected the configured API key.");
                }
                if (response.statusCode() == 429) {
                    throw new IllegalStateException("Serper rate limit reached. Retry after the provider cooldown.");
                }
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IllegalStateException("Serper search failed with HTTP " + response.statusCode());
                }
                JsonNode root = jsonMapper.readTree(response.body());
                Map<String, DiscoveryResult> deduplicated = new LinkedHashMap<>();
                for (JsonNode item : root.path("organic")) {
                    String link = item.path("link").asText("");
                    if (!isValidUrl(link)) continue;
                    String title = item.path("title").asText(companyName(link)).trim();
                    String snippet = item.path("snippet").asText("").trim();
                    URI resultUri = URI.create(link);
                    String domain = resultUri.getHost();
                    if (domain == null) continue;
                    domain = domain.replaceFirst("^www\\.", "").toLowerCase(java.util.Locale.ROOT);
                    String resultKey = resultUri.normalize().toString().replaceFirst("#.*$", "");
                    deduplicated.putIfAbsent(resultKey, new DiscoveryResult(title, link, domain, snippet));
                    if (deduplicated.size() >= maxResults) break;
                }
                return List.copyOf(deduplicated.values());
            } catch (IllegalStateException exception) {
                throw exception;
            } catch (Exception exception) {
                lastFailure = exception;
            }
        }
        throw new IllegalStateException("Serper search could not complete: "
                + (lastFailure == null ? "unknown network error" : lastFailure.getClass().getSimpleName()));
    }

    public boolean isValidUrl(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost() != null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (Exception exception) {
            return false;
        }
    }

    private String companyName(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? url : host.replaceFirst("^www\\.", "");
        } catch (Exception exception) {
            return url;
        }
    }

    public record DiscoveryResult(String title, String url, String domain, String snippet) {}
}
