package com.major.lead_scout.service;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class DiscoverySourceClassifier {
    private static final Set<String> SOCIAL_DOMAINS = Set.of(
            "linkedin.com", "facebook.com", "instagram.com", "x.com", "twitter.com",
            "tiktok.com", "youtube.com", "reddit.com", "threads.net", "medium.com",
            "github.com", "discord.com", "discord.gg", "pinterest.com", "t.me");
    private static final Set<String> DIRECTORY_DOMAINS = Set.of(
            "crunchbase.com", "clutch.co", "g2.com", "capterra.com", "glassdoor.com",
            "glassdoor.co.in", "zoominfo.com", "yelp.com", "yellowpages.com", "manta.com",
            "justdial.com", "indiamart.com", "pitchbook.com", "dealroom.co", "tracxn.com",
            "techbehemoths.com", "goodfirms.co", "softwareadvice.com", "owler.com", "cbinsights.com");
    private static final Set<String> STARTUP_LISTING_DOMAINS = Set.of(
            "inc42.com", "wellfound.com", "builtin.com", "f6s.com", "producthunt.com",
            "startupindia.gov.in", "startupblink.com", "ycombinator.com", "angel.co");
    private static final Set<String> NEWS_DOMAINS = Set.of(
            "techcrunch.com", "businessinsider.com", "economictimes.indiatimes.com",
            "yourstory.com", "forbes.com", "reuters.com", "bloomberg.com", "theguardian.com",
            "nytimes.com", "wsj.com", "news.google.com", "businesswire.com", "prnewswire.com",
            "cnbc.com", "axios.com", "venturebeat.com", "sifted.eu", "theverge.com", "wired.com",
            "bbc.com", "moneycontrol.com", "livemint.com", "timesofindia.indiatimes.com");
    private static final Pattern LISTING_HINT = Pattern.compile(
            "(?i)(?:^|[/_-])(directory|companies|startups|top[-_ ]\\d+|best[-_ ]\\d+)(?:[/_.-]|$)");
    private static final Pattern ARTICLE_HINT = Pattern.compile(
            "(?i)(?:^|[/_-])(news|article|press[-_ ]release)(?:[/_.-]|$)");

    public SourceType classify(String title, String url, String snippet) {
        URI uri;
        try {
            uri = URI.create(url == null ? "" : url);
        } catch (IllegalArgumentException exception) {
            return SourceType.IRRELEVANT;
        }
        if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()))) return SourceType.IRRELEVANT;
        String domain = normalizeDomain(uri.getHost());
        if (matchesDomain(domain, SOCIAL_DOMAINS)) return SourceType.SOCIAL_PLATFORM;
        if (matchesDomain(domain, DIRECTORY_DOMAINS)) return SourceType.COMPANY_DIRECTORY;
        if (matchesDomain(domain, STARTUP_LISTING_DOMAINS)) {
            if ("inc42.com".equals(baseDomain(domain))
                    && ARTICLE_HINT.matcher(uri.getPath() + " " + safe(title)).find()
                    && !LISTING_HINT.matcher(uri.getPath()).find()) {
                return SourceType.NEWS_ARTICLE;
            }
            return SourceType.STARTUP_LISTING;
        }
        if (matchesDomain(domain, NEWS_DOMAINS)) return SourceType.NEWS_ARTICLE;

        String pathAndTitle = uri.getPath() + " " + safe(title);
        if (LISTING_HINT.matcher(pathAndTitle).find()) return SourceType.COMPANY_DIRECTORY;
        if (ARTICLE_HINT.matcher(pathAndTitle).find()) return SourceType.NEWS_ARTICLE;
        if (title == null || title.isBlank()) return SourceType.UNKNOWN;
        return SourceType.UNKNOWN;
    }

    private static String normalizeDomain(String domain) {
        String normalized = domain.toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) normalized = normalized.substring(0, normalized.length() - 1);
        return normalized.startsWith("www.") ? normalized.substring(4) : normalized;
    }

    private static boolean matchesDomain(String domain, Set<String> knownDomains) {
        return knownDomains.stream().anyMatch(known ->
                domain.equals(known) || domain.endsWith("." + known));
    }

    private static String baseDomain(String domain) {
        if (domain.endsWith(".inc42.com") || domain.equals("inc42.com")) return "inc42.com";
        return domain;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public enum SourceType {
        OFFICIAL_COMPANY,
        COMPANY_DIRECTORY,
        STARTUP_LISTING,
        NEWS_ARTICLE,
        SOCIAL_PLATFORM,
        IRRELEVANT,
        UNKNOWN
    }
}
