package com.major.lead_scout.service;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiOutputValidatorTest {
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final AiOutputValidator validator = new AiOutputValidator();

    @Test
    void validatesStrictSchemaAndClaimLevelCitations() throws Exception {
        var output = jsonMapper.readTree("""
                {
                  "businessSummary":{"value":"Builds analytics tools","citations":["E1"]},
                  "industry":{"value":"","citations":[]},
                  "products":[{"value":"Reporting suite","citations":["E1"]}],
                  "services":[],
                  "businessModel":{"value":"","citations":[]},
                  "targetMarket":{"value":"","citations":[]},
                  "businessSignals":[],
                  "potentialChallenges":[],
                  "potentialRequirements":[]
                }
                """);

        assertDoesNotThrow(() -> validator.validateAnalysis(output, Set.of("E1")));
    }

    @Test
    void rejectsUnknownEvidenceIdsAndAdditionalProperties() throws Exception {
        var unknownCitation = jsonMapper.readTree("""
                {"value":"Claim","citations":["E2"]}
                """);
        assertThrows(IllegalStateException.class,
                () -> validator.claim(unknownCitation, "industry", Set.of("E1")));

        var extraProperty = jsonMapper.readTree("""
                {
                  "businessSummary":{"value":"","citations":[]},
                  "industry":{"value":"","citations":[]},
                  "products":[],
                  "services":[],
                  "businessModel":{"value":"","citations":[]},
                  "targetMarket":{"value":"","citations":[]},
                  "businessSignals":[],
                  "potentialChallenges":[],
                  "potentialRequirements":[],
                  "extra":"not allowed"
                }
                """);
        assertThrows(IllegalStateException.class,
                () -> validator.validateAnalysis(extraProperty, Set.of("E1")));
    }

    @Test
    void rejectsNonEmptyClaimsWithoutCitations() throws Exception {
        var claim = jsonMapper.readTree("""
                {"value":"Unsupported claim","citations":[]}
                """);

        assertThrows(IllegalStateException.class,
                () -> validator.claim(claim, "industry", Set.of("E1")));
    }
}
