package com.major.lead_scout.service;

import com.major.lead_scout.service.llm.LlmProviderRegistry;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyDiscoveryServiceTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void extractsSeveralCompaniesFromListingsVerifiesSitesAndDeduplicatesDomains() {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        String listingOne = "https://wellfound.com/companies";
        String listingTwo = "https://wellfound.com/startups";
        when(search.search("SaaS", "SaaS", "Austin")).thenReturn(List.of(
                source("SaaS startups", listingOne),
                source("More SaaS startups", listingTwo)));
        stubScrape(scraper, listingOne, scraped(listingOne, """
                <article><h2><a href="https://www.nova.example">Nova Systems</a></h2>
                <p>Nova Systems builds SaaS for Austin companies.</p></article>
                <article><h2><a href="https://acme.example">Acme Analytics</a></h2>
                <p>Acme Analytics provides SaaS services in Austin.</p></article>
                """));
        stubScrape(scraper, listingTwo, scraped(listingTwo, """
                <article><h2><a href="https://nova.example/about">Nova Systems Inc.</a></h2>
                <p>Nova Systems Inc. builds SaaS for Austin companies.</p></article>
                """));
        stubScrape(scraper, "https://www.nova.example/", scraped(
                "https://www.nova.example/", companyPage("Nova Systems")));
        stubScrape(scraper, "https://acme.example/", scraped(
                "https://acme.example/", companyPage("Acme Analytics")));
        stubScrape(scraper, "https://nova.example/about", scraped(
                "https://nova.example/about", companyPage("Nova Systems")));

        CompanyDiscoveryService service = service(search, scraper, llm);
        CompanyDiscoveryService.DiscoveryBatch result =
                service.discover("SaaS", "SaaS", "Austin", null);

        assertEquals(2, result.accepted().size());
        assertEquals(2, result.accepted().stream().map(CompanyDiscoveryService.DiscoveredCompany::websiteUrl)
                .distinct().count());
        assertTrue(result.accepted().stream()
                .noneMatch(company -> company.websiteUrl().contains("wellfound.com")));
        assertTrue(result.accepted().stream().anyMatch(company -> company.name().equals("Nova Systems")));
        assertTrue(result.accepted().stream().anyMatch(company -> company.industry() == null));
        assertTrue(result.accepted().stream().allMatch(company -> company.verifiedPage() != null));
        verify(scraper).scrapeExact(eq(listingOne), anyInt());
        verify(scraper).scrape(eq("https://nova.example/about"), anyInt());
        verify(scraper).scrape(eq("https://nova.example/about"), eq(2));
        verify(llm, never()).generateJson(eq("openai-compatible"), eq(""), eq(""), eq(""),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyDouble(), anyInt());
    }

    @Test
    void resolvesMissingWebsiteWithTargetedSearchAndVerifiesCompanyIdentity() {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        String listing = "https://wellfound.com/companies/nova";
        when(search.search("Nova", "SaaS", "Austin")).thenReturn(List.of(source("Nova", listing)));
        when(search.search("Nova Systems Nova SaaS Austin", null, null))
                .thenReturn(List.of(source("Nova Systems", "https://nova.example")));
        stubScrape(scraper, listing, scraped(listing, """
                <article><h2><a href="/companies/nova">Nova Systems</a></h2>
                <p>Nova Systems builds SaaS for Austin companies.</p></article>
                """));
        stubScrape(scraper, "https://nova.example", scraped(
                "https://nova.example", companyPage("Nova Systems")));

        CompanyDiscoveryService.DiscoveryBatch result =
                service(search, scraper, llm).discover("Nova", "SaaS", "Austin", null);

        assertEquals(1, result.accepted().size());
        assertEquals("https://nova.example", result.accepted().getFirst().websiteUrl());
        assertEquals("SUCCESS", result.accepted().getFirst().verifiedPage().status());
        verify(search).search("Nova Systems Nova SaaS Austin", null, null);
        verify(scraper).scrapeExact(eq(listing), anyInt());
        verify(scraper).scrape(eq("https://nova.example"), anyInt());
        verify(scraper).scrape(eq("https://nova.example"), eq(2));
    }

    @Test
    void cbInsightsProfileIsNeverAcceptedAsTheCompanyWebsite() {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        String listing = "https://www.cbinsights.com/company/yenmo";
        when(search.search("Yenmo", null, null)).thenReturn(List.of(source("Yenmo", listing)));
        stubScrape(scraper, listing, scraped(listing, """
                <article><h2><a href="https://www.cbinsights.com/company/yenmo">Yenmo</a></h2>
                <p>Yenmo offers financial services.</p></article>
                """));

        CompanyDiscoveryService.DiscoveryBatch result =
                service(search, scraper, llm).discover("Yenmo", null, null, null);

        assertTrue(result.accepted().isEmpty());
        verify(scraper).scrapeExact(eq(listing), anyInt());
        verify(scraper, never()).scrape(org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    @Test
    void skipsListingPagesWhenRobotsPermissionIsDenied() {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        String listing = "https://wellfound.com/companies";
        when(search.search("SaaS", null, null)).thenReturn(List.of(source("Startups", listing)));
        stubScrape(scraper, listing, new WebsiteScraperService.ScrapeResult(
                null, null, "DISALLOWED", "robots denied", "CRAWLING_RESTRICTION"));

        CompanyDiscoveryService.DiscoveryBatch result =
                service(search, scraper, llm).discover("SaaS", null, null, null);

        assertTrue(result.accepted().isEmpty());
        assertEquals(1, result.rejectedCount());
        verify(llm, never()).generateJson(eq("openai-compatible"), eq(""), eq(""), eq(""),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyDouble(), anyInt());
    }

    @Test
    void rejectsUnknownSerperSourcesInsteadOfAssumingTheyAreOfficialCompanies() {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        when(search.search("Acme", null, null))
                .thenReturn(List.of(source("Acme", "https://acme.example/about")));

        CompanyDiscoveryService.DiscoveryBatch result =
                service(search, scraper, llm).discover("Acme", null, null, null);

        assertTrue(result.accepted().isEmpty());
        assertEquals(1, result.rejectedCount());
        verify(scraper, never()).scrape(org.mockito.ArgumentMatchers.anyString(), anyInt());
        verify(llm, never()).generateJson(eq("openai-compatible"), eq(""), eq(""), eq(""),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyDouble(), anyInt());
    }

    @Test
    void usesValidatedLlmExtractionWhenListingHasNoStructuredCompanyLinks() throws Exception {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        String listing = "https://wellfound.com/companies";
        when(search.search("SaaS", "SaaS", null)).thenReturn(List.of(source("Startups", listing)));
        when(search.search("Nova Systems SaaS Austin SaaS SaaS", "SaaS", "Austin"))
                .thenReturn(List.of(source("Nova Systems", "https://nova.example")));
        stubScrape(scraper, listing, scraped(listing, """
                <main><h1>Featured companies</h1>
                <p>Nova Systems builds SaaS for Austin companies. Industry SaaS, location Austin.</p></main>
                """));
        stubScrape(scraper, "https://nova.example", scraped(
                "https://nova.example", companyPage("Nova Systems")));
        when(llm.generateJson(eq("openai-compatible"), eq("llm-key"), eq(""), eq("test-model"),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyDouble(), anyInt()))
                .thenReturn(JSON.readTree("""
                        [{
                          "name":"Nova Systems",
                          "websiteUrl":null,
                          "industry":"SaaS",
                          "location":"Austin",
                          "evidence":"Nova Systems builds SaaS for Austin companies."
                        }]
                        """));

        CompanyDiscoveryService service = new CompanyDiscoveryService(search, scraper,
                new DiscoverySourceClassifier(), new CandidateValidationService(""), llm,
                5, 15, 60, 5, 5, 10, "openai-compatible", "llm-key", "", "test-model", 1000);
        CompanyDiscoveryService.DiscoveryBatch result =
                service.discover("SaaS", "SaaS", null, null);

        assertEquals(1, result.accepted().size());
        assertEquals("SaaS", result.accepted().getFirst().industry());
        assertEquals("Austin", result.accepted().getFirst().location());
        verify(llm).generateJson(eq("openai-compatible"), eq("llm-key"), eq(""), eq("test-model"),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyDouble(), anyInt());
    }

    @Test
    void doesNotExceedConfiguredTotalScrapedPageBudget() {
        CompanySearchService search = mock(CompanySearchService.class);
        WebsiteScraperService scraper = mock(WebsiteScraperService.class);
        LlmProviderRegistry llm = mock(LlmProviderRegistry.class);
        String listing = "https://wellfound.com/companies";
        when(search.search("SaaS", null, null)).thenReturn(List.of(source("Startups", listing)));
        stubScrape(scraper, listing, scraped(listing, """
                <article><h2><a href="https://nova.example">Nova Systems</a></h2>
                <p>Nova Systems provides SaaS.</p></article>
                """));
        CompanyDiscoveryService service = new CompanyDiscoveryService(search, scraper,
                new DiscoverySourceClassifier(), new CandidateValidationService(""), llm,
                5, 5, 1, 5, 5, 5, "openai-compatible", "", "", "", 1000);

        CompanyDiscoveryService.DiscoveryBatch result =
                service.discover("SaaS", null, null, null);

        assertTrue(result.accepted().isEmpty());
        verify(scraper, times(1)).scrapeExact(org.mockito.ArgumentMatchers.anyString(), anyInt());
    }

    private CompanyDiscoveryService service(CompanySearchService search, WebsiteScraperService scraper,
                                            LlmProviderRegistry llm) {
        return new CompanyDiscoveryService(search, scraper, new DiscoverySourceClassifier(),
                new CandidateValidationService(""), llm, 5, 15, 60, 5, 5, 10,
                "openai-compatible", "", "", "", 1000);
    }

    private CompanySearchService.DiscoveryResult source(String title, String url) {
        return new CompanySearchService.DiscoveryResult(title, url, "wellfound.com", "");
    }

    private WebsiteScraperService.ScrapeResult scraped(String url, String html) {
        return new WebsiteScraperService.ScrapeResult(
                Jsoup.parse(html, url), url, "SUCCESS", null, null, 1);
    }

    private void stubScrape(WebsiteScraperService scraper, String url,
                            WebsiteScraperService.ScrapeResult result) {
        when(scraper.scrape(eq(url), anyInt())).thenReturn(result);
        when(scraper.scrapeExact(eq(url), anyInt())).thenReturn(result);
    }

    private String companyPage(String name) {
        return "<html><head><title>" + name + "</title></head><body><h1>" + name
                + "</h1><main><p>" + name + " builds software for businesses.</p></main></body></html>";
    }
}
