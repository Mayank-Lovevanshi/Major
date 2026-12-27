package com.major.lead_scout.service;

import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.util.Timeout;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class WebsiteScraperService implements AutoCloseable {
    private static final String USER_AGENT = "LeadScoutAI/1.0";
    private static final int MAX_REDIRECTS = 5;
    private static final int DEFAULT_MAX_PAGES = 8;
    private static final int MAX_CONFIGURED_PAGES = 20;
    private static final int MAX_ROBOTS_BYTES = 512 * 1024;
    private static final Duration ROBOTS_CACHE_TTL = Duration.ofHours(1);
    private static final Set<Integer> REDIRECT_CODES = Set.of(301, 302, 303, 307, 308);
    private static final Pattern RELEVANT_LINK = Pattern.compile("(?i)(about|company|product|service|contact)");
    private static final List<String> COMMON_PAGE_PATHS =
            List.of("/about-us", "/products", "/services", "/contact");
    private static final Logger logger = LoggerFactory.getLogger(WebsiteScraperService.class);

    private final CloseableHttpClient client;
    private final int maxResponseBytes;
    private final int maxPages;
    private final long domainDelayMs;
    private final int maxAttempts;
    private final long retryBaseDelayMs;
    private final HttpFetcher httpFetcher;
    private final ConcurrentHashMap<String, CachedRobots> robotsCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> robotsLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DomainLimiter> domainLimiters = new ConcurrentHashMap<>();

    public WebsiteScraperService(int timeoutMs, int maxResponseBytes, long domainDelayMs) {
        this(timeoutMs, maxResponseBytes, domainDelayMs, 2, 200, DEFAULT_MAX_PAGES);
    }

    private void logRequest(URI uri, String robotsDecision, Integer httpStatus, long startedNanos) {
        logger.atInfo()
                .addKeyValue("event", "website_scraper.request")
                .addKeyValue("companyDomain", uri.getHost())
                .addKeyValue("pageUrl", uri.toString())
                .addKeyValue("robotsDecision", robotsDecision)
                .addKeyValue("httpStatus", httpStatus)
                .addKeyValue("durationMs", Duration.ofNanos(System.nanoTime() - startedNanos).toMillis())
                .log("Website scraping request completed");
    }

    @Autowired
    public WebsiteScraperService(
            @Value("${leadscout.research.timeout-ms:8000}") int timeoutMs,
            @Value("${leadscout.research.max-response-bytes:2097152}") int maxResponseBytes,
            @Value("${leadscout.research.domain-delay-ms:1000}") long domainDelayMs,
            @Value("${leadscout.research.retry.max-attempts:2}") int maxAttempts,
            @Value("${leadscout.research.retry.base-delay-ms:200}") long retryBaseDelayMs,
            @Value("${leadscout.research.max-pages:8}") int maxPages) {
        this(timeoutMs, maxResponseBytes, domainDelayMs, maxAttempts, retryBaseDelayMs, maxPages, null);
    }

    WebsiteScraperService(int timeoutMs, int maxResponseBytes, long domainDelayMs,
                          int maxAttempts, long retryBaseDelayMs, HttpFetcher httpFetcher) {
        this(timeoutMs, maxResponseBytes, domainDelayMs, maxAttempts, retryBaseDelayMs,
                DEFAULT_MAX_PAGES, httpFetcher);
    }

    WebsiteScraperService(int timeoutMs, int maxResponseBytes, long domainDelayMs,
                          int maxAttempts, long retryBaseDelayMs, int maxPages, HttpFetcher httpFetcher) {
        if (timeoutMs <= 0 || maxResponseBytes <= 0 || domainDelayMs < 0
                || maxAttempts < 1 || retryBaseDelayMs < 0 || maxPages < 1) {
            throw new IllegalArgumentException("Timeout, response size, and page limit must be positive; "
                    + "domain delay cannot be negative.");
        }
        this.maxResponseBytes = maxResponseBytes;
        this.maxPages = Math.min(maxPages, MAX_CONFIGURED_PAGES);
        this.domainDelayMs = domainDelayMs;
        this.maxAttempts = maxAttempts;
        this.retryBaseDelayMs = retryBaseDelayMs;
        this.httpFetcher = httpFetcher;

        Timeout timeout = Timeout.ofMilliseconds(timeoutMs);
        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(timeout)
                .setSocketTimeout(timeout)
                .build();
        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(connectionConfig)
                        .setDnsResolver(new SystemDefaultDnsResolver() {
                            @Override
                            public InetAddress[] resolve(String host) throws UnknownHostException {
                                return resolvePublicAddresses(host);
                            }
                        })
                        .build();
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(timeout)
                .setResponseTimeout(timeout)
                .build();
        this.client = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableRedirectHandling()
                .build();
    }

    public ScrapeResult scrape(String url) {
        return scrape(url, maxPages);
    }

    public ScrapeResult scrape(String url, int pageLimit) {
        return scrape(url, pageLimit, true);
    }

    public ScrapeResult scrapeExact(String url, int pageLimit) {
        return scrape(url, pageLimit, false);
    }

    private ScrapeResult scrape(String url, int pageLimit, boolean followRelatedPages) {
        if (pageLimit < 1) return failure("BLOCKED", "Website page budget is exhausted.", "BUDGET_EXHAUSTED");
        ScrapeBudget pageBudget = new ScrapeBudget(Math.min(pageLimit, maxPages));
        try {
            if (url == null || url.isBlank()) {
                return failure("BLOCKED", "Website URL is invalid.", "SECURITY_BLOCK");
            }
            URI initialUri = validateDestination(URI.create(url));
            for (int attempt = 1; ; attempt++) {
                try {
                    return scrapePages(initialUri, pageBudget, followRelatedPages);
                } catch (Exception exception) {
                    if (isDestinationRejection(exception)) {
                        return failure("BLOCKED", "Website resolves to a non-public network address.",
                                "SECURITY_BLOCK");
                    }
                    if (attempt < maxAttempts && isTransient(exception)) {
                        waitBeforeRetry(attempt);
                        continue;
                    }
                    return failure(exception instanceof ScrapeException scrape ? scrape.status() : "FAILED",
                            safeFailureMessage(exception), failureCategory(exception), pageBudget.pagesFetched());
                }
            }
        } catch (IllegalArgumentException exception) {
            return failure("BLOCKED", "Website URL is invalid.", "SECURITY_BLOCK", pageBudget.pagesFetched());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return failure("FAILED", "Website research was interrupted.", "TIMEOUT", pageBudget.pagesFetched());
        } catch (ScrapeException exception) {
            return failure(exception.status(), exception.getMessage(), failureCategory(exception),
                    pageBudget.pagesFetched());
        } catch (IOException exception) {
            if (isDestinationRejection(exception)) {
                return failure("BLOCKED", "Website resolves to a non-public network address.",
                        "SECURITY_BLOCK", pageBudget.pagesFetched());
            }
            return failure("FAILED", safeFailureMessage(exception), failureCategory(exception),
                    pageBudget.pagesFetched());
        }
    }

    private ScrapeResult failure(String status, String message, String category) {
        return failure(status, message, category, 0);
    }

    private ScrapeResult failure(String status, String message, String category, int pagesFetched) {
        return new ScrapeResult(null, null, status, message, category, pagesFetched);
    }

    private boolean isTransient(Throwable failure) {
        if (failure instanceof UnknownHostException || failure instanceof SocketTimeoutException
                || failure.getClass().getSimpleName().contains("Timeout")) return true;
        String message = failure.getMessage();
        if (message == null) return false;
        java.util.regex.Matcher matcher = Pattern.compile("\\bHTTP\\s+(\\d{3})\\b").matcher(message);
        if (!matcher.find()) return false;
        int status = Integer.parseInt(matcher.group(1));
        return status >= 500;
    }

    private ScrapeResult scrapePages(URI initialUri, ScrapeBudget pageBudget,
                                     boolean followRelatedPages) throws IOException {
        List<URI> candidates = new ArrayList<>();
        Set<URI> scheduled = new LinkedHashSet<>();
        scheduleCandidate(candidates, scheduled, withoutFragment(initialUri));

        List<Document> pages = new ArrayList<>();
        List<IOException> failures = new ArrayList<>();
        for (int index = 0; index < candidates.size() && pageBudget.tryConsume(); index++) {
            URI candidate = candidates.get(index);
            try {
                FetchResponse response = fetchPage(candidate);
                Document page = Jsoup.parse(new ByteArrayInputStream(response.body()),
                        null, response.uri().toString());
                pages.add(page);
                if (followRelatedPages) {
                    for (URI linkedPage : relevantPageLinks(page, response.uri())) {
                        scheduleCandidate(candidates, scheduled, linkedPage);
                    }
                }
            } catch (IOException exception) {
                failures.add(exception);
                if (exception instanceof ScrapeException scrape
                        && ("RATE_LIMITED".equals(scrape.status())
                        || "ACCESS_DENIED".equals(scrape.status()))) break;
            }
            if (followRelatedPages && index == 0) {
                for (String path : COMMON_PAGE_PATHS) {
                    scheduleCandidate(candidates, scheduled, initialUri.resolve(path));
                }
            }
        }

        if (!pages.isEmpty()) {
            return new ScrapeResult(combinePages(pages), pages.getFirst().location(), "SUCCESS", null, null,
                    pageBudget.pagesFetched());
        }

        IOException lastFailure = failures.stream()
                .filter(failure -> !(failure instanceof ScrapeException scrape
                        && "DISALLOWED".equals(scrape.status())))
                .reduce((first, second) -> second)
                .orElse(failures.isEmpty() ? null : failures.getLast());
        if (lastFailure != null && isTransient(lastFailure)) throw lastFailure;
        if (!failures.isEmpty() && failures.stream().allMatch(failure ->
                failure instanceof ScrapeException scrape && "DISALLOWED".equals(scrape.status()))) {
            return failure("DISALLOWED", "No permitted company pages were accessible.",
                    "CRAWLING_RESTRICTION", pageBudget.pagesFetched());
        }
        if (lastFailure != null) {
            if (lastFailure instanceof ScrapeException scrape) {
                return failure(scrape.status(), scrape.getMessage(), failureCategory(scrape),
                        pageBudget.pagesFetched());
            }
            return failure("FAILED", safeFailureMessage(lastFailure), failureCategory(lastFailure),
                    pageBudget.pagesFetched());
        }
        if (pageBudget.exhausted()) {
            return failure("BLOCKED", "Website page budget is exhausted.", "BUDGET_EXHAUSTED",
                    pageBudget.pagesFetched());
        }
        return failure("FAILED", "No permitted company pages were accessible.", "NETWORK_ERROR",
                pageBudget.pagesFetched());
    }

    private static Document combinePages(List<Document> pages) {
        Document combined = Jsoup.parse("<html><head></head><body></body></html>",
                pages.getFirst().location());
        combined.title(pages.getFirst().title());
        String description = pages.getFirst().select("meta[name=description]").attr("content").trim();
        if (!description.isEmpty()) {
            combined.head().appendElement("meta").attr("name", "description").attr("content", description);
        }

        Element main = combined.body().appendElement("main");
        Set<String> seenText = new HashSet<>();
        for (Document page : pages) {
            Document cleanPage = page.clone();
            cleanPage.select("nav, header, footer, aside, script, style, noscript, svg, iframe, form, "
                    + "[role=navigation], [aria-hidden=true]").remove();
            List<Element> blocks = cleanPage.select("h1, h2, h3, p, li");
            if (blocks.isEmpty()) {
                appendUniqueText(main, "p", cleanPage.body().text(), seenText);
            } else {
                for (Element block : blocks) {
                    appendUniqueText(main, block.normalName(), block.text(), seenText);
                }
            }
        }
        return combined;
    }

    private static void appendUniqueText(Element target, String tag, String text, Set<String> seenText) {
        String value = text.replaceAll("\\s+", " ").trim();
        if (!value.isEmpty() && seenText.add(value.toLowerCase(Locale.ROOT))) {
            target.appendElement(tag).text(value);
        }
    }

    private void scheduleCandidate(List<URI> candidates, Set<URI> scheduled, URI candidate) {
        URI normalized = withoutFragment(candidate);
        if (candidates.size() < maxPages && scheduled.add(normalized)) candidates.add(normalized);
    }

    static List<URI> relevantPageLinks(Document page, URI pageUri) {
        LinkedHashSet<URI> links = new LinkedHashSet<>();
        for (Element anchor : page.select("a[href]")) {
            String href = anchor.attr("href");
            try {
                URI candidate = withoutFragment(pageUri.resolve(href).normalize());
                if (sameOrigin(pageUri, candidate)
                        && RELEVANT_LINK.matcher(candidate.getPath() + " " + anchor.text()).find()) {
                    links.add(candidate);
                }
            } catch (IllegalArgumentException ignored) {
                // Malformed and non-HTTP links are not crawl candidates.
            }
        }
        return List.copyOf(links);
    }

    private static URI withoutFragment(URI uri) {
        String value = uri.toString();
        int fragment = value.indexOf('#');
        return URI.create(fragment < 0 ? value : value.substring(0, fragment)).normalize();
    }

    private static boolean sameOrigin(URI left, URI right) {
        return left.getScheme() != null && right.getScheme() != null
                && left.getHost() != null && right.getHost() != null
                && left.getScheme().equalsIgnoreCase(right.getScheme())
                && left.getHost().equalsIgnoreCase(right.getHost())
                && effectivePort(left) == effectivePort(right);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private void waitBeforeRetry(int attempt) throws InterruptedException {
        long delay = retryBaseDelayMs;
        for (int retry = 1; retry < attempt; retry++) delay = Math.min(delay * 2, 5000);
        if (delay > 0) Thread.sleep(delay);
    }

    String failureCategory(Throwable failure) {
        if (failure instanceof ScrapeException scrape
                && "DISALLOWED".equals(scrape.status())) return "CRAWLING_RESTRICTION";
        if (failure instanceof ScrapeException scrape
                && "RATE_LIMITED".equals(scrape.status())) return "RATE_LIMIT";
        if (failure instanceof ScrapeException scrape
                && "ACCESS_DENIED".equals(scrape.status())) return "HTTP_ERROR";
        if (failure instanceof ScrapeException
                && failure.getMessage() != null
                && failure.getMessage().toLowerCase(Locale.ROOT).contains("robots")) {
            return "CRAWLING_RESTRICTION";
        }
        if (failure instanceof UnknownHostException) return "DNS_FAILURE";
        if (failure.getClass().getSimpleName().contains("Timeout")
                || failure instanceof SocketTimeoutException) return "TIMEOUT";
        String message = failure.getMessage();
        if (message != null && message.matches("(?s).*\\bHTTP\\s+\\d{3}\\b.*")) return "HTTP_ERROR";
        if (failure instanceof IllegalArgumentException) return "PARSING_FAILURE";
        return "NETWORK_ERROR";
    }

    private String safeFailureMessage(Throwable failure) {
        if (failure instanceof ScrapeException scrape) return scrape.getMessage();
        String category = failureCategory(failure);
        return switch (category) {
            case "TIMEOUT" -> "Website request timed out.";
            case "DNS_FAILURE" -> "Website hostname could not be resolved.";
            case "HTTP_ERROR" -> "Website returned an HTTP error.";
            case "PARSING_FAILURE" -> "Website response could not be parsed.";
            default -> "Website research failed due to a network error.";
        };
    }

    @Override
    public void close() throws IOException {
        client.close();
    }

    private FetchResponse fetchPage(URI initialUri) throws IOException {
        URI current = initialUri;
        Set<String> visited = new HashSet<>();
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            current = validateDestination(current);
            if (!visited.add(current.toString())) {
                throw new ScrapeException("FAILED", "Website returned a redirect loop.");
            }
            long requestStarted = System.nanoTime();
            boolean allowed;
            try {
                allowed = robotsAllowed(current);
            } catch (IOException exception) {
                logRequest(current, "ROBOTS_UNAVAILABLE", null, requestStarted);
                throw exception;
            }
            if (!allowed) {
                logRequest(current, "DISALLOW", null, requestStarted);
                throw new ScrapeException("DISALLOWED", "Scraping is disallowed by the website's robots.txt.");
            }
            FetchResponse response;
            try {
                acquireDomainSlot(current);
                response = execute(current, maxResponseBytes, false);
            } catch (IOException exception) {
                logRequest(current, "ALLOW", null, requestStarted);
                throw exception;
            }
            logRequest(current, "ALLOW", response.statusCode(), requestStarted);
            if (!REDIRECT_CODES.contains(response.statusCode())) {
                if (response.statusCode() == 429) {
                    throw new ScrapeException("RATE_LIMITED", "Website rate limit reached (HTTP 429).");
                }
                if (response.statusCode() == 401 || response.statusCode() == 403
                        || response.statusCode() == 451) {
                    throw new ScrapeException("ACCESS_DENIED",
                            "Website denied access (HTTP " + response.statusCode() + ").");
                }
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new ScrapeException("FAILED",
                            "Website returned HTTP " + response.statusCode() + ".");
                }
                if (!isHtml(response.contentType())) {
                    throw new ScrapeException("FAILED",
                            "Website response is not HTML or XHTML.");
                }
                return response;
            }
            if (redirectCount == MAX_REDIRECTS || response.location() == null) {
                throw new ScrapeException("FAILED", "Website exceeded the redirect limit.");
            }
            URI redirected;
            try {
                redirected = current.resolve(response.location()).normalize();
            } catch (IllegalArgumentException exception) {
                throw new ScrapeException("FAILED", "Website returned an invalid redirect URL.");
            }
            if ("https".equalsIgnoreCase(current.getScheme())
                    && "http".equalsIgnoreCase(redirected.getScheme())) {
                throw new ScrapeException("BLOCKED", "HTTPS-to-HTTP redirects are not allowed.");
            }
            current = redirected;
        }
        throw new ScrapeException("FAILED", "Website exceeded the redirect limit.");
    }

    private boolean robotsAllowed(URI uri) throws IOException {
        String origin = origin(uri);
        CachedRobots cached = robotsCache.get(origin);
        if (cached == null || cached.expiresAtMillis() <= System.currentTimeMillis()) {
            Object lock = robotsLocks.computeIfAbsent(origin, ignored -> new Object());
            synchronized (lock) {
                cached = robotsCache.get(origin);
                if (cached == null || cached.expiresAtMillis() <= System.currentTimeMillis()) {
                    try {
                        cached = new CachedRobots(fetchRobots(uri),
                                System.currentTimeMillis() + ROBOTS_CACHE_TTL.toMillis(), null);
                    } catch (IOException exception) {
                        long ttl = exception instanceof ScrapeException scrape
                                && "RATE_LIMITED".equals(scrape.status())
                                ? Duration.ofMinutes(1).toMillis() : ROBOTS_CACHE_TTL.toMillis();
                        cached = new CachedRobots(null, System.currentTimeMillis() + ttl, exception);
                    }
                    robotsCache.put(origin, cached);
                }
            }
        }
        if (cached.failure() != null) throw cached.failure();
        return cached.policy().allows(uri);
    }

    private RobotsPolicy fetchRobots(URI siteUri) throws IOException {
        URI current;
        try {
            current = new URI(siteUri.getScheme(), null, siteUri.getHost(), siteUri.getPort(),
                    "/robots.txt", null, null);
        } catch (Exception exception) {
            throw new ScrapeException("BLOCKED", "Could not construct a safe robots.txt URL.");
        }
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            current = validateDestination(current);
            long requestStarted = System.nanoTime();
            FetchResponse response;
            try {
                acquireDomainSlot(current);
                response = execute(current, Math.min(maxResponseBytes, MAX_ROBOTS_BYTES), true);
            } catch (IOException exception) {
                logRequest(current, "ROBOTS_UNAVAILABLE", null, requestStarted);
                throw exception;
            }
            if (REDIRECT_CODES.contains(response.statusCode())) {
                if (redirectCount == MAX_REDIRECTS || response.location() == null) {
                    throw new ScrapeException("BLOCKED", "Could not safely resolve robots.txt redirects.");
                }
                logRequest(current, "ROBOTS_REDIRECT", response.statusCode(), requestStarted);
                try {
                    URI redirected = current.resolve(response.location()).normalize();
                    if ("https".equalsIgnoreCase(current.getScheme())
                            && "http".equalsIgnoreCase(redirected.getScheme())) {
                        throw new ScrapeException("BLOCKED", "HTTPS-to-HTTP redirects are not allowed.");
                    }
                    current = redirected;
                } catch (IllegalArgumentException exception) {
                    throw new ScrapeException("BLOCKED", "robots.txt returned an invalid redirect URL.");
                }
                continue;
            }
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                logRequest(current, "ROBOTS_POLICY_LOADED", status, requestStarted);
                return RobotsPolicy.parse(new String(response.body(), StandardCharsets.UTF_8));
            }
            if (REDIRECT_CODES.contains(status)) {
                logRequest(current, "ROBOTS_REDIRECT", status, requestStarted);
            }
            if (status == 404 || status == 410) {
                logRequest(current, "ROBOTS_UNAVAILABLE_ALLOW", status, requestStarted);
                return RobotsPolicy.allowAll();
            }
            if (status >= 400 && status < 500) {
                logRequest(current, "ROBOTS_UNAVAILABLE_DENY", status, requestStarted);
                throw new ScrapeException("BLOCKED",
                        "Scraping denied because robots.txt access was not permitted.");
            }
            if (status == 429) {
                logRequest(current, "ROBOTS_RATE_LIMITED", status, requestStarted);
                throw new ScrapeException("RATE_LIMITED", "Website rate limit reached retrieving robots.txt.");
            }
            if (status >= 500) {
                logRequest(current, "ROBOTS_UNAVAILABLE_DENY", status, requestStarted);
                throw new ScrapeException("FAILED", "Website returned HTTP " + status
                        + " while retrieving robots.txt.");
            }
            throw new ScrapeException("BLOCKED",
                    "Scraping denied because robots.txt could not be retrieved safely.");
        }
        throw new ScrapeException("BLOCKED", "Could not safely resolve robots.txt redirects.");
    }

    private FetchResponse execute(URI uri, int byteLimit, boolean robots) throws IOException {
        if (httpFetcher != null) return httpFetcher.fetch(uri, byteLimit, robots);
        org.apache.hc.client5.http.classic.methods.HttpGet request =
                new org.apache.hc.client5.http.classic.methods.HttpGet(uri);
        request.setHeader("User-Agent", USER_AGENT);
        request.setHeader("Accept", robots ? "text/plain" : "text/html, application/xhtml+xml");
        HttpClientResponseHandler<FetchResponse> handler = response -> readResponse(response, uri, byteLimit, robots);
        try {
            return client.execute(request, handler);
        } catch (IOException exception) {
            if (isDestinationRejection(exception)) {
                throw new ScrapeException("BLOCKED", "Website resolves to a non-public network address.");
            }
            throw exception;
        }
    }

    private FetchResponse readResponse(ClassicHttpResponse response, URI uri,
                                       int byteLimit, boolean robots) throws IOException {
        int statusCode = response.getCode();
        String location = response.getFirstHeader("Location") == null
                ? null : response.getFirstHeader("Location").getValue();
        String contentType = response.getFirstHeader("Content-Type") == null
                ? "" : response.getFirstHeader("Content-Type").getValue();
        if (REDIRECT_CODES.contains(statusCode) || statusCode < 200 || statusCode >= 300) {
            discardLimited(response.getEntity(), byteLimit);
            return new FetchResponse(statusCode, uri, location, contentType, new byte[0]);
        }
        String mediaType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (!robots && !isHtml(mediaType)) {
            throw new ScrapeException("FAILED", "Website response is not HTML or XHTML.");
        }
        HttpEntity entity = response.getEntity();
        if (entity == null) {
            return new FetchResponse(statusCode, uri, location, contentType, new byte[0]);
        }
        if (entity.getContentLength() > byteLimit) {
            throw new ScrapeException("FAILED", "Website response exceeds the configured size limit.");
        }
        try (InputStream input = entity.getContent()) {
            return new FetchResponse(statusCode, uri, location, contentType, readLimited(input, byteLimit));
        }
    }

    private void discardLimited(HttpEntity entity, int byteLimit) throws IOException {
        if (entity == null) return;
        if (entity.getContentLength() > byteLimit) {
            throw new ScrapeException("FAILED", "Website response exceeds the configured size limit.");
        }
        try (InputStream input = entity.getContent()) {
            readLimited(input, byteLimit);
        }
    }

    byte[] readLimited(InputStream input, int byteLimit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(byteLimit, 8192));
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > byteLimit) {
                throw new ScrapeException("FAILED", "Website response exceeds the configured size limit.");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private URI validateDestination(URI uri) throws IOException {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (uri.getRawUserInfo() != null || host == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                || uri.getPort() == 0 || uri.getPort() > 65535) {
            throw new ScrapeException("BLOCKED", "Website URL is not a permitted HTTP(S) destination.");
        }
        String unwrappedHost = host.replaceAll("^\\[|\\]$", "");
        String normalizedHost;
        try {
            normalizedHost = unwrappedHost.contains(":")
                    ? unwrappedHost.toLowerCase(Locale.ROOT)
                    : IDN.toASCII(unwrappedHost, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException exception) {
            throw new ScrapeException("BLOCKED", "Website hostname is invalid.");
        }
        if (isLocalHostname(normalizedHost)) {
            throw new ScrapeException("BLOCKED", "Website hostname is not publicly routable.");
        }
        resolvePublicAddresses(normalizedHost);
        return uri;
    }

    private static boolean isLocalHostname(String host) {
        return host.equals("localhost") || host.endsWith(".localhost")
                || host.equals("local") || host.endsWith(".local")
                || host.equals("internal") || host.endsWith(".internal")
                || host.endsWith(".home.arpa") || host.endsWith(".test")
                || host.endsWith(".invalid");
    }

    private static InetAddress[] resolvePublicAddresses(String host) throws UnknownHostException {
        if (isLocalHostname(host.toLowerCase(Locale.ROOT))) {
            throw new DestinationRejectedException();
        }
        InetAddress[] addresses = InetAddress.getAllByName(host);
        if (addresses.length == 0) {
            throw new UnknownHostException("Hostname did not resolve.");
        }
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new DestinationRejectedException();
            }
        }
        return addresses;
    }

    static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            return !inCidr(bytes, new byte[]{0, 0, 0, 0}, 8)
                    && !inCidr(bytes, new byte[]{(byte) 100, 64, 0, 0}, 10)
                    && !inCidr(bytes, new byte[]{(byte) 192, 0, 0, 0}, 24)
                    && !inCidr(bytes, new byte[]{(byte) 192, 0, 2, 0}, 24)
                    && !inCidr(bytes, new byte[]{(byte) 192, (byte) 88, 99, 0}, 24)
                    && !inCidr(bytes, new byte[]{(byte) 198, 18, 0, 0}, 15)
                    && !inCidr(bytes, new byte[]{(byte) 198, 51, 100, 0}, 24)
                    && !inCidr(bytes, new byte[]{(byte) 203, 0, 113, 0}, 24)
                    && (bytes[0] & 0xff) < 224;
        }
        if (address instanceof Inet6Address) {
            return inCidr(bytes, new byte[]{0x20, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0}, 3)
                    && !inCidr(bytes, new byte[]{0x20, 0x01, 0x0d, (byte) 0xb8,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 32)
                    && !inCidr(bytes, new byte[]{0x20, 0x01, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 32)
                    && !inCidr(bytes, new byte[]{0x20, 0x01, 0, 2,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 48)
                    && !inCidr(bytes, new byte[]{0x20, 0x01, 0, 0x10,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 28)
                    && !inCidr(bytes, new byte[]{0x20, 0x01, 0, 0x20,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 28)
                    && !inCidr(bytes, new byte[]{0x20, 0x02, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 16)
                    && !inCidr(bytes, new byte[]{0x3f, (byte) 0xff, 0, 0,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 20)
                    && !inCidr(bytes, new byte[]{0, 0x64, (byte) 0xff, (byte) 0x9b,
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 96)
                    && !inCidr(bytes, new byte[]{0, 0x64, (byte) 0xff, (byte) 0x9b,
                    0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}, 48);
        }
        return false;
    }

    private static boolean inCidr(byte[] address, byte[] network, int prefixLength) {
        int wholeBytes = prefixLength / 8;
        int remainingBits = prefixLength % 8;
        for (int i = 0; i < wholeBytes; i++) {
            if (address[i] != network[i]) return false;
        }
        if (remainingBits == 0) return true;
        int mask = 0xff << (8 - remainingBits);
        return ((address[wholeBytes] & 0xff) & mask) == ((network[wholeBytes] & 0xff) & mask);
    }

    private boolean isDestinationRejection(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof DestinationRejectedException) return true;
        }
        return false;
    }

    private void acquireDomainSlot(URI uri) throws IOException {
        String domain = uri.getHost().toLowerCase(Locale.ROOT);
        domainLimiters.computeIfAbsent(domain, ignored -> new DomainLimiter(domainDelayMs)).acquire();
    }

    private static String origin(URI uri) {
        int port = uri.getPort() < 0 ? ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80) : uri.getPort();
        return uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getHost().toLowerCase(Locale.ROOT)
                + ":" + port;
    }

    static boolean isHtml(String contentType) {
        String mediaType = contentType == null ? "" : contentType.split(";", 2)[0].trim()
                .toLowerCase(Locale.ROOT);
        return "text/html".equals(mediaType) || "application/xhtml+xml".equals(mediaType);
    }

    public record ScrapeResult(Document document, String finalUrl, String status, String error,
                               String failureCategory, int pagesFetched) {
        public ScrapeResult(Document document, String finalUrl, String status, String error,
                            String failureCategory) {
            this(document, finalUrl, status, error, failureCategory, 0);
        }

        public boolean succeeded() {
            return document != null && "SUCCESS".equals(status);
        }
    }

    private static final class ScrapeBudget {
        private final int limit;
        private int pagesFetched;

        private ScrapeBudget(int limit) {
            this.limit = limit;
        }

        private boolean tryConsume() {
            if (pagesFetched >= limit) return false;
            pagesFetched++;
            return true;
        }

        private int pagesFetched() {
            return pagesFetched;
        }

        private boolean exhausted() {
            return pagesFetched >= limit;
        }
    }

    @FunctionalInterface
    interface HttpFetcher {
        FetchResponse fetch(URI uri, int byteLimit, boolean robots) throws IOException;
    }

    record FetchResponse(int statusCode, URI uri, String location, String contentType, byte[] body) {}
    private record CachedRobots(RobotsPolicy policy, long expiresAtMillis, IOException failure) {}

    private static final class DomainLimiter {
        private final long delayNanos;
        private long nextRequestNanos;

        private DomainLimiter(long delayMs) {
            this.delayNanos = Duration.ofMillis(delayMs).toNanos();
        }

        private synchronized void acquire() throws IOException {
            long now = System.nanoTime();
            long waitNanos = nextRequestNanos - now;
            if (waitNanos > 0) {
                try {
                    long millis = waitNanos / 1_000_000;
                    int nanos = (int) (waitNanos % 1_000_000);
                    Thread.sleep(millis, nanos);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted while throttling website requests.", exception);
                }
            }
            nextRequestNanos = System.nanoTime() + delayNanos;
        }
    }

    static final class RobotsPolicy {
        private final List<Rule> rules;

        private RobotsPolicy(List<Rule> rules) {
            this.rules = rules;
        }

        static RobotsPolicy allowAll() {
            return new RobotsPolicy(List.of());
        }

        static RobotsPolicy parse(String content) {
            List<AgentGroup> groups = new ArrayList<>();
            AgentGroup group = null;
            for (String rawLine : content.split("\\R")) {
                String line = rawLine.split("#", 2)[0].trim();
                int separator = line.indexOf(':');
                if (separator < 0) continue;
                String directive = line.substring(0, separator).trim().toLowerCase(Locale.ROOT);
                String value = line.substring(separator + 1).trim();
                if ("user-agent".equals(directive)) {
                    if (group == null || group.hasRules) {
                        group = new AgentGroup();
                        groups.add(group);
                    }
                    group.agents.add(value.toLowerCase(Locale.ROOT));
                } else if (group != null && ("allow".equals(directive) || "disallow".equals(directive))) {
                    group.hasRules = true;
                    if (!value.isEmpty()) group.rules.add(new Rule(value, "allow".equals(directive)));
                }
            }

            int bestMatch = -1;
            List<Rule> selected = new ArrayList<>();
            for (AgentGroup candidate : groups) {
                int specificity = candidate.agents.stream()
                        .filter(agent -> !agent.isEmpty() && !"*".equals(agent))
                        .filter(agent -> USER_AGENT.toLowerCase(Locale.ROOT).startsWith(agent))
                        .mapToInt(String::length).max().orElse(-1);
                if (specificity < 0 && candidate.agents.contains("*")) specificity = 0;
                if (specificity < 0) continue;
                if (specificity > bestMatch) {
                    bestMatch = specificity;
                    selected.clear();
                }
                if (specificity == bestMatch) selected.addAll(candidate.rules);
            }
            return new RobotsPolicy(selected);
        }

        boolean allows(URI uri) {
            String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
            if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
            Rule winner = null;
            for (Rule rule : rules) {
                if (rule.matches(path) && (winner == null
                        || rule.specificity() > winner.specificity()
                        || (rule.specificity() == winner.specificity() && rule.allow()))) {
                    winner = rule;
                }
            }
            return winner == null || winner.allow();
        }
    }

    private static final class AgentGroup {
        private final List<String> agents = new ArrayList<>();
        private final List<Rule> rules = new ArrayList<>();
        private boolean hasRules;
    }

    private record Rule(String path, boolean allow) {
        private int specificity() {
            return (int) path.chars().filter(character -> character != '*' && character != '$').count();
        }

        private boolean matches(String candidate) {
            StringBuilder regex = new StringBuilder("^");
            for (int i = 0; i < path.length(); i++) {
                char character = path.charAt(i);
                if (character == '*') regex.append(".*");
                else if (character == '$' && i == path.length() - 1) regex.append('$');
                else regex.append(Pattern.quote(String.valueOf(character)));
            }
            return Pattern.compile(regex.toString()).matcher(candidate).find();
        }
    }

    private static final class ScrapeException extends IOException {
        private final String status;

        private ScrapeException(String status, String message) {
            super(message);
            this.status = status;
        }

        private String status() {
            return status;
        }
    }

    private static final class DestinationRejectedException extends UnknownHostException {
        private DestinationRejectedException() {
            super("Destination is not publicly routable.");
        }
    }
}
