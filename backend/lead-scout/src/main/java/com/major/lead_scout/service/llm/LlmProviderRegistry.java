package com.major.lead_scout.service.llm;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Component
public class LlmProviderRegistry {
    private final Map<String, LlmProvider> providers;
    private final Map<String, CircuitBreaker> breakers = new ConcurrentHashMap<>();
    private final int maxAttempts;
    private final long baseDelayMs;
    private final int failureThreshold;
    private final long circuitOpenMs;

    public LlmProviderRegistry(java.util.List<LlmProvider> providers,
                               @Value("${leadscout.llm.retry.max-attempts:3}") int maxAttempts,
                               @Value("${leadscout.llm.retry.base-delay-ms:200}") long baseDelayMs,
                               @Value("${leadscout.llm.circuit.failure-threshold:5}") int failureThreshold,
                               @Value("${leadscout.llm.circuit.open-ms:30000}") long circuitOpenMs) {
        if (maxAttempts < 1 || baseDelayMs < 0 || failureThreshold < 1 || circuitOpenMs < 1) {
            throw new IllegalArgumentException("LLM retry and circuit-breaker settings are invalid.");
        }
        this.providers = providers.stream()
                .collect(Collectors.toUnmodifiableMap(LlmProvider::id, Function.identity()));
        this.maxAttempts = maxAttempts;
        this.baseDelayMs = baseDelayMs;
        this.failureThreshold = failureThreshold;
        this.circuitOpenMs = circuitOpenMs;
    }

    public JsonNode generateJson(String providerId, String apiKey, String baseUrl, String model,
                                 String systemPrompt, String userPrompt, double temperature, int timeoutMs) {
        LlmProvider provider = resolve(providerId);
        return execute(provider, () -> provider.generateJson(apiKey, baseUrl, model, systemPrompt,
                userPrompt, temperature, timeoutMs));
    }

    public double[] embed(String providerId, String apiKey, String baseUrl, String model,
                          String input, String taskType, int dimensions, int timeoutMs) {
        LlmProvider provider = resolve(providerId);
        return execute(provider,
                () -> provider.embed(apiKey, baseUrl, model, input, taskType, dimensions, timeoutMs));
    }

    public String embeddingProfile(String providerId, String baseUrl, String model, int dimensions) {
        LlmProvider provider = resolve(providerId);
        String normalizedBase = baseUrl == null || baseUrl.isBlank()
                ? provider.defaultBaseUrl()
                : baseUrl.trim().replaceAll("/+$", "");
        String profile = provider.id() + "|" + normalizedBase + "|"
                + (model == null ? "" : model.trim()) + "|" + dimensions;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(profile.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private LlmProvider resolve(String providerId) {
        String normalized = providerId == null ? "" : providerId.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("openai") || normalized.equals("openai_compatible")) {
            normalized = "openai-compatible";
        }
        LlmProvider provider = providers.get(normalized);
        if (provider == null) {
            throw new IllegalArgumentException(
                    "Unsupported LLM provider '" + providerId + "'. Supported providers: openai-compatible, gemini.");
        }
        return provider;
    }

    private <T> T execute(LlmProvider provider, Supplier<T> request) {
        CircuitBreaker breaker = breakers.computeIfAbsent(provider.id(), ignored -> new CircuitBreaker());
        breaker.beforeCall();
        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                T result = request.get();
                breaker.succeeded();
                return result;
            } catch (RuntimeException exception) {
                lastFailure = exception;
                if (!retryable(exception) || attempt == maxAttempts) break;
                try {
                    sleepBeforeRetry(attempt);
                } catch (IllegalStateException interrupted) {
                    lastFailure = interrupted;
                    break;
                }
            }
        }
        if (retryable(lastFailure)) breaker.failed();
        else breaker.succeeded();
        throw lastFailure;
    }

    private boolean retryable(RuntimeException exception) {
        if (exception instanceof IllegalArgumentException) return false;
        String message = exception.getMessage();
        if (message != null && (message.startsWith("Set ") || message.contains("was interrupted")
                || message.contains("circuit is open"))) {
            return false;
        }
        if (message != null) {
            java.util.regex.Matcher httpStatus = java.util.regex.Pattern
                    .compile("HTTP (\\d{3})").matcher(message);
            if (httpStatus.find()) {
                int status = Integer.parseInt(httpStatus.group(1));
                return status == 408 || status == 429 || status >= 500;
            }
        }
        return true;
    }

    private void sleepBeforeRetry(int attempt) {
        long delay = Math.min(baseDelayMs, 5000);
        for (int retry = 1; retry < attempt && delay < 5000; retry++) {
            delay = Math.min(delay * 2, 5000);
        }
        if (delay == 0) return;
        try {
            Thread.sleep(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM retry was interrupted", exception);
        }
    }

    private final class CircuitBreaker {
        private int failures;
        private long openUntil;
        private boolean halfOpenCallInProgress;

        synchronized void beforeCall() {
            long now = System.currentTimeMillis();
            if (openUntil > now) {
                throw new IllegalStateException("LLM provider circuit is open; retry later.");
            }
            if (openUntil != 0) {
                if (halfOpenCallInProgress) {
                    throw new IllegalStateException("LLM provider circuit is open; retry later.");
                }
                halfOpenCallInProgress = true;
            }
        }

        synchronized void succeeded() {
            failures = 0;
            openUntil = 0;
            halfOpenCallInProgress = false;
        }

        synchronized void failed() {
            failures++;
            halfOpenCallInProgress = false;
            if (failures >= failureThreshold) {
                openUntil = System.currentTimeMillis() + circuitOpenMs;
            }
        }
    }
}
