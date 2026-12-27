package com.major.lead_scout.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PipelineServiceTest {
    @Test
    void companyRagOnlyReceivesEvidenceFromItsVerifiedOfficialDomain() {
        ResearchEvidence listingEvidence = new ResearchEvidence("listing", "Company listing text",
                "https://wellfound.com/companies/nova", "SEARCH_RESULT", "now");
        ResearchEvidence officialEvidence = new ResearchEvidence("official", "Official company text",
                "https://www.nova.example/about", "WEBSITE", "now");
        ResearchEvidence newsEvidence = new ResearchEvidence("news", "News article text",
                "https://news.example/nova", "NEWS", "now");

        List<ResearchEvidence> ragEvidence = PipelineService.ragEvidenceForOfficialSite(
                "https://nova.example", List.of(listingEvidence, officialEvidence, newsEvidence));

        assertEquals(List.of(officialEvidence), ragEvidence);
    }
}
