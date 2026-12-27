package com.major.lead_scout.service;

import com.major.lead_scout.service.DiscoverySourceClassifier.SourceType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DiscoverySourceClassifierTest {
    private final DiscoverySourceClassifier classifier = new DiscoverySourceClassifier();

    @Test
    void classifiesKnownDirectoryStartupAndNewsDomainsBeforeConsideringCompanies() {
        assertEquals(SourceType.COMPANY_DIRECTORY,
                classifier.classify("Acme", "https://www.crunchbase.com/organization/acme", ""));
        assertEquals(SourceType.COMPANY_DIRECTORY,
                classifier.classify("Yenmo", "https://www.cbinsights.com/company/yenmo", ""));
        assertEquals(SourceType.STARTUP_LISTING,
                classifier.classify("Startups", "https://wellfound.com/companies", ""));
        assertEquals(SourceType.NEWS_ARTICLE,
                classifier.classify("Funding news", "https://techcrunch.com/2026/01/funding", ""));
        assertEquals(SourceType.SOCIAL_PLATFORM,
                classifier.classify("Acme", "https://www.linkedin.com/company/acme", ""));
    }

    @Test
    void leavesUnrecognizedBusinessDomainsUnknownAndRejectsNonHttpResults() {
        assertEquals(SourceType.UNKNOWN,
                classifier.classify("Acme", "https://acme.example/about", "A company"));
        assertEquals(SourceType.IRRELEVANT,
                classifier.classify("Acme", "javascript:alert(1)", ""));
    }

    @Test
    void classifiesDirectoryAndArticlePathsDeterministically() {
        assertEquals(SourceType.COMPANY_DIRECTORY,
                classifier.classify("Software firms", "https://example.com/startups/directory", ""));
        assertEquals(SourceType.NEWS_ARTICLE,
                classifier.classify("Acme announcement", "https://example.com/news/acme", ""));
    }
}
