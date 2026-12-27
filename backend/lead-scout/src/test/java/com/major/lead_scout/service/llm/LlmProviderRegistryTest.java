package com.major.lead_scout.service.llm;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LlmProviderRegistryTest {
    @Test
    void retriesFailedProviderRequestsWithConfiguredAttemptLimit() {
        AtomicInteger calls = new AtomicInteger();
        LlmProvider provider = new StubProvider() {
            @Override
            public JsonNode generateJson(String apiKey, String baseUrl, String model, String systemPrompt,
                                         String userPrompt, double temperature, int timeoutMs) {
                if (calls.incrementAndGet() < 3) throw new IllegalStateException("temporary failure");
                return JsonMapper.builder().build().createObjectNode().put("ok", true);
            }
        };
        LlmProviderRegistry registry = new LlmProviderRegistry(List.of(provider), 3, 0, 5, 1000);

        assertEquals(true, registry.generateJson("stub", "key", "", "model",
                "system", "user", 0.2, 100).path("ok").asBoolean());
        assertEquals(3, calls.get());
    }

    @Test
    void opensCircuitAfterRepeatedFailedRequests() {
        AtomicInteger calls = new AtomicInteger();
        LlmProvider provider = new StubProvider() {
            @Override
            public JsonNode generateJson(String apiKey, String baseUrl, String model, String systemPrompt,
                                         String userPrompt, double temperature, int timeoutMs) {
                calls.incrementAndGet();
                throw new IllegalStateException("provider unavailable");
            }
        };
        LlmProviderRegistry registry = new LlmProviderRegistry(List.of(provider), 1, 0, 1, 1000);

        assertThrows(IllegalStateException.class, () -> request(registry));
        assertThrows(IllegalStateException.class, () -> request(registry));
        assertEquals(1, calls.get());
    }

    @Test
    void doesNotRetryNonTransientHttpFailures() {
        AtomicInteger calls = new AtomicInteger();
        LlmProvider provider = new StubProvider() {
            @Override
            public JsonNode generateJson(String apiKey, String baseUrl, String model, String systemPrompt,
                                         String userPrompt, double temperature, int timeoutMs) {
                calls.incrementAndGet();
                throw new IllegalStateException("LLM provider returned HTTP 401");
            }
        };
        LlmProviderRegistry registry = new LlmProviderRegistry(List.of(provider), 3, 0, 5, 1000);

        assertThrows(IllegalStateException.class, () -> request(registry));
        assertEquals(1, calls.get());
    }

    private void request(LlmProviderRegistry registry) {
        registry.generateJson("stub", "key", "", "model", "system", "user", 0.2, 100);
    }

    private abstract static class StubProvider implements LlmProvider {
        @Override public String id() { return "stub"; }
        @Override public String defaultBaseUrl() { return "https://example.test"; }
        @Override public JsonNode generateJson(String apiKey, String baseUrl, String model,
                                               String systemPrompt, String userPrompt,
                                               double temperature, int timeoutMs) {
            return JsonMapper.builder().build().createObjectNode();
        }
        @Override public double[] embed(String apiKey, String baseUrl, String model, String input,
                                        String taskType, int dimensions, int timeoutMs) {
            return new double[]{1.0};
        }
    }
}
