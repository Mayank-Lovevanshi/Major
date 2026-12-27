package com.major.lead_scout.service;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class AiOutputValidator {
    private static final int MAX_CLAIMS_PER_LIST = 20;
    private static final Set<String> ANALYSIS_FIELDS = Set.of(
            "businessSummary", "industry", "products", "services", "businessModel", "targetMarket",
            "businessSignals", "potentialChallenges", "potentialRequirements");
    private static final Set<String> STRATEGY_FIELDS = Set.of(
            "painPoints", "relevance", "supportingEvidence", "recommendedRole",
            "outreachStrategy", "communicationAngle", "confidence");
    private static final Set<String> OUTREACH_FIELDS = Set.of("subject", "body");

    public void validateAnalysis(JsonNode output, Set<String> evidenceIds) {
        requireFields(output, ANALYSIS_FIELDS);
        for (String field : List.of("businessSummary", "industry", "businessModel", "targetMarket")) {
            claim(output.get(field), field, evidenceIds);
        }
        for (String field : List.of("products", "services", "businessSignals",
                "potentialChallenges", "potentialRequirements")) {
            claims(output.get(field), field, evidenceIds);
        }
    }

    public void validateStrategy(JsonNode output, Set<String> evidenceIds) {
        requireFields(output, STRATEGY_FIELDS);
        claims(output.get("painPoints"), "painPoints", evidenceIds);
        claim(output.get("relevance"), "relevance", evidenceIds);
        claims(output.get("supportingEvidence"), "supportingEvidence", evidenceIds);
        claim(output.get("recommendedRole"), "recommendedRole", evidenceIds);
        claim(output.get("outreachStrategy"), "outreachStrategy", evidenceIds);
        claim(output.get("communicationAngle"), "communicationAngle", evidenceIds);
        JsonNode confidence = output.get("confidence");
        if (confidence == null || !confidence.isIntegralNumber()
                || confidence.intValue() < 0 || confidence.intValue() > 100) {
            throw invalid("confidence must be an integer from 0 to 100");
        }
    }

    public void validateOutreach(JsonNode output, Set<String> evidenceIds) {
        requireFields(output, OUTREACH_FIELDS);
        claim(output.get("subject"), "subject", evidenceIds);
        claim(output.get("body"), "body", evidenceIds);
    }

    public ClaimValue claim(JsonNode node, String field, Set<String> evidenceIds) {
        if (node == null || !node.isObject() || !hasExactlyFields(node, Set.of("value", "citations"))) {
            throw invalid(field + " must contain exactly value and citations");
        }
        JsonNode value = node.get("value");
        int maxLength = field.equals("subject") ? 500 : 10000;
        if (value == null || !value.isTextual() || value.asText().length() > maxLength) {
            throw invalid(field + ".value must be a string of at most " + maxLength + " characters");
        }
        JsonNode citations = node.get("citations");
        if (citations == null || !citations.isArray()) {
            throw invalid(field + ".citations must be an array");
        }
        List<String> ids = new ArrayList<>();
        for (JsonNode citation : citations) {
            if (!citation.isTextual() || !evidenceIds.contains(citation.asText())) {
                throw invalid(field + ".citations contains an unknown evidence ID");
            }
            if (ids.contains(citation.asText())) {
                throw invalid(field + ".citations contains a duplicate evidence ID");
            }
            ids.add(citation.asText());
        }
        if (!value.asText().isBlank() && ids.isEmpty()) {
            throw invalid(field + " must cite evidence when its value is non-empty");
        }
        if (value.asText().isBlank() && !ids.isEmpty()) {
            throw invalid(field + " cannot cite evidence when its value is empty");
        }
        return new ClaimValue(value.asText(), List.copyOf(ids));
    }

    public List<ClaimValue> claims(JsonNode node, String field, Set<String> evidenceIds) {
        if (node == null || !node.isArray()) {
            throw invalid(field + " must be an array");
        }
        if (node.size() > MAX_CLAIMS_PER_LIST) {
            throw invalid(field + " cannot contain more than " + MAX_CLAIMS_PER_LIST + " claims");
        }
        List<ClaimValue> values = new ArrayList<>();
        for (int i = 0; i < node.size(); i++) {
            ClaimValue value = claim(node.get(i), field + "[" + i + "]", evidenceIds);
            if (value.value().isBlank()) {
                throw invalid(field + " cannot contain empty claims");
            }
            values.add(value);
        }
        return List.copyOf(values);
    }

    private void requireFields(JsonNode node, Set<String> fields) {
        if (node == null || !node.isObject() || !hasExactlyFields(node, fields)) {
            throw invalid("output must be an object with exactly these fields: " + fields);
        }
    }

    private boolean hasExactlyFields(JsonNode node, Set<String> fields) {
        if (node.size() != fields.size()) return false;
        return new HashSet<>(node.propertyNames()).equals(fields);
    }

    private IllegalStateException invalid(String message) {
        return new IllegalStateException("LLM output failed schema validation: " + message);
    }

    public record ClaimValue(String value, List<String> citations) {}
}
