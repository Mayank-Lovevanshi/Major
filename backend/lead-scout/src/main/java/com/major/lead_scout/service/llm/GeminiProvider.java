package com.major.lead_scout.service.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.major.lead_scout.service.PipelineFailureDiagnostics;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class GeminiProvider implements LlmProvider {
    private static final Logger logger = LoggerFactory.getLogger(GeminiProvider.class);
    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    @Override
    public String id() {
        return "gemini";
    }

    @Override
    public String defaultBaseUrl() {
        return DEFAULT_BASE_URL;
    }

    @Override
    public JsonNode generateJson(String apiKey, String baseUrl, String model, String systemPrompt,
                                 String userPrompt, double temperature, int timeoutMs) {
        requireConfiguration(apiKey, model, "LLM_API_KEY", "LLM_MODEL");
        long startedAt = System.nanoTime();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))));
            body.put("contents", List.of(Map.of("role", "user",
                    "parts", List.of(Map.of("text", userPrompt)))));
            body.put("generationConfig", Map.of(
                    "temperature", temperature,
                    "responseMimeType", "application/json"));

            HttpRequest request = request(baseUrl, model, "generateContent", apiKey, body, timeoutMs);
            JsonNode root = jsonMapper.readTree(send(request, "Gemini LLM"));
            JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
            StringBuilder content = new StringBuilder();
            for (JsonNode part : parts) {
                if (part.hasNonNull("text")) content.append(part.path("text").asText());
            }
            String json = content.toString().trim();
            if (json.isBlank()) throw new IllegalStateException("Gemini returned empty output");
            JsonNode result = jsonMapper.readTree(json);
            var event = logger.atInfo()
                    .addKeyValue("event", "ai.provider.request.completed")
                    .addKeyValue("provider", id())
                    .addKeyValue("operation", "generation")
                    .addKeyValue("model", model)
                    .addKeyValue("durationMs", elapsedMillis(startedAt));
            event.addKeyValue("tokenUsageAvailable",
                    addTokenUsage(event, root.path("usageMetadata"), true));
            event.log("AI provider request completed");
            return result;
        } catch (IllegalStateException exception) {
            logFailure("generation", model, startedAt, exception);
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            IllegalStateException failure = new IllegalStateException("Gemini LLM request was interrupted", exception);
            logFailure("generation", model, startedAt, failure);
            throw failure;
        } catch (Exception exception) {
            IllegalStateException failure = new IllegalStateException(
                    "Gemini LLM request failed: " + exception.getClass().getSimpleName(), exception);
            logFailure("generation", model, startedAt, failure);
            throw failure;
        }
    }

    @Override
    public double[] embed(String apiKey, String baseUrl, String model, String input,
                          String taskType, int dimensions, int timeoutMs) {
        requireConfiguration(apiKey, model, "EMBEDDING_API_KEY", "EMBEDDING_MODEL");
        long startedAt = System.nanoTime();
        try {
            Map<String, Object> content = Map.of("parts", List.of(Map.of("text", input)));
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", "models/" + model);
            body.put("content", content);
            if (taskType != null && !taskType.isBlank()) body.put("taskType", taskType);
            if (dimensions > 0) body.put("outputDimensionality", dimensions);

            HttpRequest request = request(baseUrl, model, "embedContent", apiKey, body, timeoutMs);
            JsonNode root = jsonMapper.readTree(send(request, "Gemini embedding"));
            JsonNode values = root.path("embedding").path("values");
            if (!values.isArray() || values.isEmpty()) {
                throw new IllegalStateException("Gemini returned an invalid embedding response");
            }
            double[] vector = new double[values.size()];
            double norm = 0;
            for (int i = 0; i < values.size(); i++) {
                if (!values.get(i).isNumber()) {
                    throw new IllegalArgumentException("Gemini returned a non-numeric embedding value");
                }
                vector[i] = values.get(i).doubleValue();
                if (!Double.isFinite(vector[i])) {
                    throw new IllegalArgumentException("Gemini returned a non-finite embedding value");
                }
                norm = Math.hypot(norm, vector[i]);
            }
            if (!Double.isFinite(norm) || norm == 0) {
                throw new IllegalArgumentException("Gemini returned a zero or invalid embedding");
            }
            var event = logger.atInfo()
                    .addKeyValue("event", "ai.provider.request.completed")
                    .addKeyValue("provider", id())
                    .addKeyValue("operation", "embedding")
                    .addKeyValue("model", model)
                    .addKeyValue("dimensions", vector.length)
                    .addKeyValue("durationMs", elapsedMillis(startedAt));
            event.addKeyValue("tokenUsageAvailable",
                    addTokenUsage(event, root.path("usageMetadata"), false));
            event.log("AI provider request completed");
            return vector;
        } catch (IllegalStateException exception) {
            logFailure("embedding", model, startedAt, exception);
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            IllegalStateException failure = new IllegalStateException(
                    "Gemini embedding request was interrupted", exception);
            logFailure("embedding", model, startedAt, failure);
            throw failure;
        } catch (Exception exception) {
            IllegalStateException failure = new IllegalStateException(
                    "Gemini embedding request failed: " + exception.getClass().getSimpleName(), exception);
            logFailure("embedding", model, startedAt, failure);
            throw failure;
        }
    }

    private boolean addTokenUsage(org.slf4j.spi.LoggingEventBuilder event, JsonNode usage,
                                  boolean hasOutputTokens) {
        boolean available = false;
        if (usage.path("promptTokenCount").isNumber()) {
            event.addKeyValue("inputTokens", usage.path("promptTokenCount").asInt());
            available = true;
        }
        if (hasOutputTokens && usage.path("candidatesTokenCount").isNumber()) {
            event.addKeyValue("outputTokens", usage.path("candidatesTokenCount").asInt());
            available = true;
        }
        if (usage.path("totalTokenCount").isNumber()) {
            event.addKeyValue("totalTokens", usage.path("totalTokenCount").asInt());
            available = true;
        }
        return available;
    }

    private void logFailure(String operation, String model, long startedAt, RuntimeException exception) {
        logger.atError()
                .addKeyValue("event", "ai.provider.request.failed")
                .addKeyValue("provider", id())
                .addKeyValue("operation", operation)
                .addKeyValue("model", model)
                .addKeyValue("durationMs", elapsedMillis(startedAt))
                .addKeyValue("errorType", exception.getClass().getSimpleName())
                .addKeyValue("httpStatus", PipelineFailureDiagnostics.httpStatus(exception))
                .addKeyValue("failureCategory", PipelineFailureDiagnostics.failureCategory(exception))
                .setCause(exception)
                .log("AI provider request failed");
    }

    private long elapsedMillis(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    private HttpRequest request(String baseUrl, String model, String method, String apiKey,
                               Map<String, Object> body, int timeoutMs) throws Exception {
        String base = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl;
        String encodedModel = URLEncoder.encode(model, StandardCharsets.UTF_8).replace("+", "%20");
        String url = base.replaceAll("/+$", "") + "/models/" + encodedModel + ":" + method;
        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(body)))
                .build();
    }

    private String send(HttpRequest request, String operation) throws Exception {
        HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String reason = response.statusCode() == 429 ? " (rate limit or quota exceeded)" : "";
            throw new IllegalStateException(operation + " provider returned HTTP "
                    + response.statusCode() + reason);
        }
        return response.body();
    }

    private void requireConfiguration(String apiKey, String model, String keySetting, String modelSetting) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Set " + keySetting + " for Gemini.");
        }
        if (model == null || model.isBlank()) {
            throw new IllegalStateException("Set " + modelSetting + " for Gemini.");
        }
    }
}
