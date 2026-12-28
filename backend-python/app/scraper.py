"""Web extraction using Requests + BeautifulSoup with Playwright fallback for JS-heavy SPAs."""

from __future__ import annotations

import logging
import time
from urllib.parse import urljoin, urlparse

import requests
from bs4 import BeautifulSoup

from app.config import get_settings
from app.security import (
    enforce_rate_limit,
    is_public_url,
    is_robots_allowed,
    llm_judge_filter,
    strip_untrusted_html,
)

logger = logging.getLogger(__name__)
USER_AGENT = "LeadScoutAI/1.0 (public research)"
RELEVANT_PATHS = ("about", "company", "product", "service", "team", "leadership", "career", "contact")


def _fetch_static_html(url: str, timeout: int) -> tuple[str, str, int]:
    resp = requests.get(
        url,
        headers={"User-Agent": USER_AGENT},
        timeout=timeout,
        allow_redirects=True,
    )
    resp.raise_for_status()
    return resp.text, str(resp.url), resp.status_code


def _fetch_playwright_html(url: str, timeout_ms: int) -> str:
    """Headless Chromium rendering for JavaScript-heavy single-page applications."""
    from playwright.sync_api import sync_playwright

    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        try:
            page = browser.new_page(user_agent=USER_AGENT)
            page.goto(url, wait_until="networkidle", timeout=timeout_ms)
            return page.content()
        finally:
            browser.close()


def _needs_playwright(clean_text: str, raw_html: str) -> bool:
    if len(clean_text) >= 250:
        return False
    lowered = raw_html.lower()
    return any(sig in lowered for sig in ("__next", "id=\"root\"", "id=\"app\"", "ng-version", "react"))


def _discover_internal_links(html: str, base_url: str, max_links: int) -> list[str]:
    host = (urlparse(base_url).hostname or "").lower()
    soup = BeautifulSoup(html, "html.parser")
    seen: set[str] = {base_url.rstrip("/")}
    links: list[str] = []

    for a in soup.find_all("a", href=True):
        candidate = urljoin(base_url, a["href"]).split("#")[0]
        parsed = urlparse(candidate)
        if parsed.scheme not in {"http", "https"}:
            continue
        if (parsed.hostname or "").lower() != host:
            continue
        if not any(term in parsed.path.lower() for term in RELEVANT_PATHS):
            continue
        norm = candidate.rstrip("/")
        if norm in seen:
            continue
        seen.add(norm)
        links.append(candidate)
        if len(links) >= max_links:
            break
    return links


def extract_company_pages(base_url: str) -> dict:
    """Fetch public pages with robots.txt, rate limiting, exponential backoff,
    Playwright fallback, payload stripping, and prompt-injection screening.
    """
    settings = get_settings()
    if not is_public_url(base_url):
        return {
            "status": "BLOCKED",
            "pages": [],
            "error": "URL rejected by SSRF/public-address policy.",
            "used_playwright": False,
        }

    pages: list[dict] = []
    errors: list[str] = []
    to_visit = [base_url]
    visited: set[str] = set()
    used_playwright_any = False

    while to_visit and len(pages) < settings.research_max_pages:
        url = to_visit.pop(0)
        if url.rstrip("/") in visited:
            continue
        visited.add(url.rstrip("/"))

        if not is_robots_allowed(url, USER_AGENT):
            errors.append(f"Disallowed by robots.txt: {url}")
            continue

        raw_html = ""
        final_url = url
        used_pw = False

        for attempt in range(1, settings.research_max_retries + 1):
            try:
                enforce_rate_limit(url)
                raw_html, final_url, _ = _fetch_static_html(url, settings.research_timeout_seconds)
                clean_text = strip_untrusted_html(raw_html)

                if settings.enable_playwright and _needs_playwright(clean_text, raw_html):
                    try:
                        raw_html = _fetch_playwright_html(final_url, settings.research_timeout_seconds * 1000)
                        clean_text = strip_untrusted_html(raw_html)
                        used_pw = True
                        used_playwright_any = True
                    except Exception as pw_exc:
                        logger.info("Playwright fallback skipped for %s: %s", final_url, pw_exc)

                judge = llm_judge_filter(clean_text)
                pages.append(
                    {
                        "url": final_url,
                        "text": clean_text,
                        "used_playwright": used_pw,
                        "injection_flagged": judge.isInjection,
                        "injection_risk": judge.riskLevel,
                        "injection_reasons": judge.reasons,
                    }
                )

                # Discover internal about/products/services/team/contact pages from the homepage
                if len(pages) == 1:
                    remaining = max(0, settings.research_max_pages - 1)
                    to_visit.extend(_discover_internal_links(raw_html, final_url, remaining))
                break
            except Exception as exc:
                if attempt < settings.research_max_retries:
                    backoff = settings.research_retry_backoff_seconds * (2 ** (attempt - 1))
                    time.sleep(backoff)
                    continue
                errors.append(f"Failed to fetch {url} after {attempt} attempts: {exc}")

    status = "SUCCESS" if pages else "FAILED"
    return {
        "status": status,
        "pages": pages,
        "errors": errors,
        "used_playwright": used_playwright_any,
    }
