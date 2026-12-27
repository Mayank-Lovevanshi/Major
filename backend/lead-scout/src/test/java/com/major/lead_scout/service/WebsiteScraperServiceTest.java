package com.major.lead_scout.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;

import java.net.InetAddress;
import java.net.URI;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebsiteScraperServiceTest {
    private final WebsiteScraperService scraper = new WebsiteScraperService(1000, 1024, 0);

    @AfterEach
    void closeScraper() throws Exception {
        scraper.close();
    }

    @Test
    void blocksPrivateAndSpecialUseAddressesButAllowsPublicAddresses() throws Exception {
        for (String address : new String[]{
                "127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1",
                "100.64.0.1", "169.254.1.1", "192.0.2.1", "224.0.0.1",
                "::1", "fc00::1", "fe80::1", "2001:db8::1", "2001:10::1",
                "2002::1", "3fff::1"}) {
            assertFalse(WebsiteScraperService.isPublicAddress(InetAddress.getByName(address)), address);
        }
        assertTrue(WebsiteScraperService.isPublicAddress(InetAddress.getByName("8.8.8.8")));
        assertTrue(WebsiteScraperService.isPublicAddress(
                InetAddress.getByName("2606:4700:4700::1111")));
    }

    @Test
    void refusesLoopbackUrlsBeforeMakingARequest() {
        WebsiteScraperService.ScrapeResult result = scraper.scrape("http://127.0.0.1/private");

        assertEquals("BLOCKED", result.status());
        assertTrue(result.error().contains("non-public network address"));
        assertFalse(result.succeeded());
    }

    @Test
    void rejectsNonHttpUrlsAndCredentials() {
        assertEquals("BLOCKED", scraper.scrape("file:///etc/passwd").status());
        assertEquals("BLOCKED", scraper.scrape("http://user:password@example.com/").status());
    }

    @Test
    void classifiesTransientResearchFailuresWithoutExposingProviderDetails() {
        assertEquals("TIMEOUT", scraper.failureCategory(new SocketTimeoutException("private detail")));
        assertEquals("DNS_FAILURE", scraper.failureCategory(new UnknownHostException("private detail")));
        assertEquals("HTTP_ERROR", scraper.failureCategory(new IOException("Website returned HTTP 503.")));
    }

    @Test
    void appliesTheMostSpecificRobotsRulesAndIgnoresOtherCrawlers() throws Exception {
        WebsiteScraperService.RobotsPolicy policy = WebsiteScraperService.RobotsPolicy.parse("""
                User-agent: OtherBot
                Disallow: /

                User-agent: LeadScoutAI
                Disallow: /private
                Allow: /private/public$
                """);

        assertFalse(policy.allows(URI.create("https://example.com/private/data")));
        assertTrue(policy.allows(URI.create("https://example.com/private/public")));
        assertFalse(policy.allows(URI.create("https://example.com/private/public/more")));
        assertTrue(policy.allows(URI.create("https://example.com/public")));
    }

    @Test
    void wildcardRobotsRulesApplyOnlyToUnmatchedUserAgents() throws Exception {
        WebsiteScraperService.RobotsPolicy policy = WebsiteScraperService.RobotsPolicy.parse("""
                User-agent: *
                Disallow: /blocked/*
                """);

        assertFalse(policy.allows(URI.create("https://example.com/blocked/path")));
        assertTrue(policy.allows(URI.create("https://example.com/public")));
    }

    @Test
    void discoversRelevantSameOriginPagesOnly() {
        var page = org.jsoup.Jsoup.parse("""
                <a href="/company/about">About Us</a>
                <a href="/catalog">Products</a>
                <a href="https://elsewhere.example/services">Services</a>
                <a href="/careers">Careers</a>
                """, "https://example.com/");

        assertEquals(List.of(
                URI.create("https://example.com/company/about"),
                URI.create("https://example.com/catalog")),
                WebsiteScraperService.relevantPageLinks(page, URI.create("https://example.com/")));
    }

    @Test
    void scrapesLinkedPagesPartiallyAndCachesRobotsWhileCleaningDuplicateContent() throws Exception {
        URI origin = URI.create("http://8.8.8.8/");
        List<URI> requestedPages = new ArrayList<>();
        int[] robotsRequests = {0};
        WebsiteScraperService.HttpFetcher fixture = (uri, byteLimit, robots) -> {
            if (robots) {
                robotsRequests[0]++;
                return fixtureResponse(200, uri, null, "text/plain",
                        "User-agent: LeadScoutAI\nDisallow: /private\n");
            }
            requestedPages.add(uri);
            return switch (uri.getPath()) {
                case "/" -> fixtureResponse(200, uri, null, "text/html", """
                        <html><head><title>Company</title>
                        <meta name="description" content="Useful company description"></head>
                        <body><nav>Menu item</nav><script>secret script text</script>
                        <style>.hidden { display:none }</style><h1>Company</h1>
                        <p>Shared company statement.</p>
                        <a href="/company/story">About Us</a>
                        <a href="/private/contact">Contact</a></body></html>
                        """);
                case "/company/story" -> fixtureResponse(200, uri, null, "text/html", """
                        <main><h2>About our company</h2><p>Shared company statement.</p>
                        <p>Distinct company story.</p></main><footer>Footer text</footer>
                        """);
                default -> fixtureResponse(404, uri, null, "text/html", "");
            };
        };
        try (WebsiteScraperService fixtureScraper =
                     new WebsiteScraperService(1000, 1024, 0, 1, 0, fixture)) {
            WebsiteScraperService.ScrapeResult first = fixtureScraper.scrape(origin.toString());
            WebsiteScraperService.ScrapeResult second = fixtureScraper.scrape(origin.toString());

            assertTrue(first.succeeded(), first.error());
            assertTrue(second.succeeded(), second.error());
            assertEquals(1, robotsRequests[0]);
            assertEquals(2, requestedPages.stream().filter(uri -> "/company/story".equals(uri.getPath())).count());
            assertFalse(requestedPages.stream().anyMatch(uri -> "/private/contact".equals(uri.getPath())));
            assertTrue(first.document().text().contains("Distinct company story."));
            assertFalse(first.document().text().contains("Menu item"));
            assertFalse(first.document().text().contains("secret script text"));
            assertFalse(first.document().text().contains("Footer text"));
            assertEquals(1, occurrences(first.document().text(), "Shared company statement."));
        }
    }

    @Test
    void respectsConfiguredPageBudgetWhenFollowingCompanyLinks() throws Exception {
        List<URI> requestedPages = new ArrayList<>();
        WebsiteScraperService.HttpFetcher fixture = (uri, byteLimit, robots) -> {
            if (robots) return fixtureResponse(200, uri, null, "text/plain", "User-agent: *\n");
            requestedPages.add(uri);
            return fixtureResponse(200, uri, null, "text/html",
                    "<main><h1>Example Company</h1><a href='/about'>About</a></main>");
        };
        try (WebsiteScraperService fixtureScraper =
                     new WebsiteScraperService(1000, 1024, 0, 1, 0, 1, fixture)) {
            WebsiteScraperService.ScrapeResult result = fixtureScraper.scrape("http://8.8.8.8/");
            assertTrue(result.succeeded(), result.error());
        }
        assertEquals(List.of(URI.create("http://8.8.8.8/")), requestedPages);
    }

    @Test
    void exactScrapeDoesNotFetchLinkedOrGenericPages() throws Exception {
        List<URI> requestedPages = new ArrayList<>();
        WebsiteScraperService.HttpFetcher fixture = (uri, byteLimit, robots) -> {
            if (robots) return fixtureResponse(200, uri, null, "text/plain", "User-agent: *\n");
            requestedPages.add(uri);
            return fixtureResponse(200, uri, null, "text/html", """
                    <main><h1>Directory listing</h1><a href="/about-us">About</a>
                    <a href="/products">Products</a><a href="/company/yenmo">Yenmo profile</a></main>
                    """);
        };
        try (WebsiteScraperService fixtureScraper =
                     new WebsiteScraperService(1000, 1024, 0, 1, 0, fixture)) {
            WebsiteScraperService.ScrapeResult result =
                    fixtureScraper.scrapeExact("http://8.8.8.8/companies", 5);

            assertTrue(result.succeeded(), result.error());
            assertEquals(1, result.pagesFetched());
        }
        assertEquals(List.of(URI.create("http://8.8.8.8/companies")), requestedPages);
    }

    @Test
    void rechecksRobotsBeforeFetchingRedirectTargets() throws Exception {
        List<URI> requestedPages = new ArrayList<>();
        WebsiteScraperService.HttpFetcher fixture = (uri, byteLimit, robots) -> {
            if (robots) {
                return fixtureResponse(200, uri, null, "text/plain", "User-agent: *\nDisallow: /private\n");
            }
            requestedPages.add(uri);
            if ("/".equals(uri.getPath())) {
                return fixtureResponse(302, uri, "/private/redirected", "text/html", "");
            }
            return fixtureResponse(404, uri, null, "text/html", "");
        };
        try (WebsiteScraperService fixtureScraper =
                     new WebsiteScraperService(1000, 1024, 0, 1, 0, fixture)) {
            fixtureScraper.scrape("http://8.8.8.8/");
        }

        assertFalse(requestedPages.stream().anyMatch(uri -> "/private/redirected".equals(uri.getPath())));
    }

    @Test
    void stopsScrapingAfterAccessDenialOrRateLimit() throws Exception {
        for (int status : new int[]{403, 429}) {
            List<URI> requestedPages = new ArrayList<>();
            WebsiteScraperService.HttpFetcher fixture = (uri, byteLimit, robots) -> {
                if (robots) return fixtureResponse(200, uri, null, "text/plain", "User-agent: *\n");
                requestedPages.add(uri);
                return fixtureResponse(status, uri, null, "text/html", "");
            };
            try (WebsiteScraperService fixtureScraper =
                         new WebsiteScraperService(1000, 1024, 0, 1, 0, fixture)) {
                WebsiteScraperService.ScrapeResult result = fixtureScraper.scrape("http://8.8.8.8/");
                assertEquals(status == 429 ? "RATE_LIMITED" : "ACCESS_DENIED", result.status());
            }
            assertEquals(List.of(URI.create("http://8.8.8.8/")), requestedPages);
        }
    }

    @Test
    void treatsMissingRobotsAsUnavailableButFailsClosedOnServerErrors() throws Exception {
        for (int robotsStatus : new int[]{404, 403, 503}) {
            List<URI> requestedPages = new ArrayList<>();
            WebsiteScraperService.HttpFetcher fixture = (uri, byteLimit, robots) -> {
                if (robots) return fixtureResponse(robotsStatus, uri, null, "text/plain", "");
                requestedPages.add(uri);
                return fixtureResponse(200, uri, null, "text/html", "<main><p>Company data</p></main>");
            };
            try (WebsiteScraperService fixtureScraper =
                         new WebsiteScraperService(1000, 1024, 0, 1, 0, fixture)) {
                WebsiteScraperService.ScrapeResult result = fixtureScraper.scrape("http://8.8.8.8/");
                if (robotsStatus == 404) {
                    assertTrue(result.succeeded(), result.error());
                    assertFalse(requestedPages.isEmpty());
                } else {
                    assertFalse(result.succeeded());
                    assertEquals("CRAWLING_RESTRICTION", result.failureCategory());
                    assertTrue(requestedPages.isEmpty());
                }
            }
        }
    }

    @Test
    void enforcesResponseSizeAndAcceptsOnlyHtmlMediaTypes() throws Exception {
        assertArrayEquals(new byte[]{1, 2, 3},
                scraper.readLimited(new ByteArrayInputStream(new byte[]{1, 2, 3}), 3));
        assertThrows(IOException.class,
                () -> scraper.readLimited(new ByteArrayInputStream(new byte[]{1, 2, 3, 4}), 3));
        assertTrue(WebsiteScraperService.isHtml("text/html; charset=utf-8"));
        assertTrue(WebsiteScraperService.isHtml("application/xhtml+xml"));
        assertFalse(WebsiteScraperService.isHtml("application/pdf"));
    }

    private static WebsiteScraperService.FetchResponse fixtureResponse(
            int status, URI uri, String location, String contentType, String body) {
        return new WebsiteScraperService.FetchResponse(status, uri, location, contentType,
                body.getBytes(StandardCharsets.UTF_8));
    }

    private static int occurrences(String text, String value) {
        return (text.length() - text.replace(value, "").length()) / value.length();
    }
}
