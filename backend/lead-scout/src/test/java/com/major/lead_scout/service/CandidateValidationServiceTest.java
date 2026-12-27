package com.major.lead_scout.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CandidateValidationServiceTest {
    private final CandidateValidationService validation =
            new CandidateValidationService("linkedin.com,glassdoor.co.in");

    @Test
    void rejectsDirectoriesAndSocialSubdomainsWithAnExplicitReason() {
        CandidateValidationService.ValidationResult result = validation.validate(
                "Cloud logistics company", "https://in.linkedin.com/company/cloud",
                "A cloud logistics provider", "cloud logistics companies");

        assertFalse(result.accepted());
        assertEquals("in.linkedin.com", result.normalizedDomain());
        assertTrue(result.rejectionReason().contains("configured"));
    }

    @Test
    void rejectsCandidatesUnrelatedToSpecificSearchTerms() {
        CandidateValidationService.ValidationResult result = validation.validate(
                "Apartment rental portal", "https://rental.example/",
                "Find apartments and homes for your next move.", "cold chain logistics companies");

        assertFalse(result.accepted());
        assertTrue(result.rejectionReason().contains("do not match"));
    }

    @Test
    void acceptsRelevantOfficialDomainsAndNormalizesTheirHost() {
        CandidateValidationService.ValidationResult result = validation.validate(
                "Northstar | Logistics Software", "https://www.northstar.example/about",
                "Cold chain logistics software for growing businesses.",
                "cold chain logistics companies");

        assertTrue(result.accepted());
        assertEquals("northstar.example", result.normalizedDomain());
    }

    @Test
    void rejectsInvalidAndNonHttpUrls() {
        assertFalse(validation.validate("Example", "file:///tmp/document", "logistics",
                "logistics companies").accepted());
        assertFalse(validation.validate("Example", "not a URL", "logistics",
                "logistics companies").accepted());
    }
}
