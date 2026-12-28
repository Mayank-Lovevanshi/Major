"""Web discovery adapters supporting Google Custom Search, SerpAPI, Tavily, and Serper."""

from __future__ import annotations

import logging
from urllib.parse import urlparse
import requests

from app.config import get_settings

logger = logging.getLogger(__name__)

# Common directory/social aggregators filtered out during discovery (Sec. 3.3.1 & 4.1)
EXCLUDED_DOMAINS = {
    "linkedin.com",
    "facebook.com",
    "instagram.com",
    "twitter.com",
    "x.com",
    "youtube.com",
    "glassdoor.com",
    "glassdoor.co.in",
    "indeed.com",
    "scribd.com",
    "slideshare.net",
    "wikipedia.org",
    "yelp.com",
    "justdial.com",
    "indiamart.com",
    "clutch.co",
    "crunchbase.com",
}


def normalize_domain(url: str) -> str:
    parsed = urlparse(url if "://" in url else f"https://{url}")
    host = (parsed.hostname or "").lower().strip()
    if host.startswith("www."):
        host = host[4:]
    return host


def is_excluded_domain(domain: str) -> bool:
    return any(domain == d or domain.endswith(f".{d}") for d in EXCLUDED_DOMAINS)


def _search_tavily(query: str, max_results: int) -> list[dict]:
    settings = get_settings()
    if not settings.tavily_api_key:
        raise RuntimeError("TAVILY_API_KEY is not configured.")
    resp = requests.post(
        "https://api.tavily.com/search",
        json={"api_key": settings.tavily_api_key, "query": query, "max_results": max_results},
        timeout=settings.research_timeout_seconds,
    )
    resp.raise_for_status()
    return [
        {"title": r.get("title", ""), "url": r.get("url", ""), "snippet": r.get("content", "")}
        for r in resp.json().get("results", [])
    ]


def _search_serpapi(query: str, max_results: int) -> list[dict]:
    settings = get_settings()
    if not settings.serpapi_api_key:
        raise RuntimeError("SERPAPI_API_KEY is not configured.")
    resp = requests.get(
        "https://serpapi.com/search.json",
        params={"q": query, "api_key": settings.serpapi_api_key, "num": max_results},
        timeout=settings.research_timeout_seconds,
    )
    resp.raise_for_status()
    return [
        {"title": r.get("title", ""), "url": r.get("link", ""), "snippet": r.get("snippet", "")}
        for r in resp.json().get("organic_results", [])
    ]


def _search_google_cse(query: str, max_results: int) -> list[dict]:
    settings = get_settings()
    if not settings.google_cse_api_key or not settings.google_cse_cx:
        raise RuntimeError("GOOGLE_CSE_API_KEY and GOOGLE_CSE_CX are required.")
    resp = requests.get(
        "https://www.googleapis.com/customsearch/v1",
        params={
            "key": settings.google_cse_api_key,
            "cx": settings.google_cse_cx,
            "q": query,
            "num": min(max_results, 10),
        },
        timeout=settings.research_timeout_seconds,
    )
    resp.raise_for_status()
    return [
        {"title": r.get("title", ""), "url": r.get("link", ""), "snippet": r.get("snippet", "")}
        for r in resp.json().get("items", [])
    ]


def _search_serper(query: str, max_results: int) -> list[dict]:
    settings = get_settings()
    if not settings.serper_api_key:
        raise RuntimeError("SERPER_API_KEY is not configured.")
    resp = requests.post(
        "https://google.serper.dev/search",
        headers={"X-API-KEY": settings.serper_api_key, "Content-Type": "application/json"},
        json={"q": query, "num": max_results},
        timeout=settings.research_timeout_seconds,
    )
    resp.raise_for_status()
    return [
        {"title": r.get("title", ""), "url": r.get("link", ""), "snippet": r.get("snippet", "")}
        for r in resp.json().get("organic", [])
    ]


def discover_companies(queries: list[str], max_companies: int = 10) -> list[dict]:
    """Run targeted search queries, deduplicate by domain, and remove directory aggregators."""
    settings = get_settings()
    provider = settings.search_provider.lower()
    dispatch = {
        "tavily": _search_tavily,
        "serpapi": _search_serpapi,
        "google_cse": _search_google_cse,
        "serper": _search_serper,
    }
    search_fn = dispatch.get(provider)
    if search_fn is None:
        raise ValueError(f"Unsupported SEARCH_PROVIDER: {provider}")

    seen_domains: set[str] = set()
    candidates: list[dict] = []

    for q in queries:
        try:
            raw_results = search_fn(q, max_companies)
        except Exception as exc:
            logger.warning("Search query failed (%s): %s", q, exc)
            continue

        for item in raw_results:
            url = item.get("url", "")
            domain = normalize_domain(url)
            if not domain or domain in seen_domains or is_excluded_domain(domain):
                continue
            seen_domains.add(domain)
            candidates.append(
                {
                    "company_name": (item.get("title") or domain).split(" - ")[0].split(" | ")[0].strip()[:200],
                    "domain": domain,
                    "website": f"https://{domain}",
                    "source_url": url,
                    "snippet": item.get("snippet", ""),
                    "search_provider": provider,
                }
            )
            if len(candidates) >= max_companies:
                return candidates

    return candidates
