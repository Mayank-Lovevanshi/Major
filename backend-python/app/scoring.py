"""Explainable 5-factor weighted lead scoring model (Sec. 3.7, Table 5).

Lscore = sum(W_i * F_i) for i = 1..5, where F_i in [0, 1] and sum(W_i) == 100.
Default weights:
  - industry_category_match: 25
  - pain_point_relevance: 25
  - company_size_region_fit: 20
  - decision_maker_availability: 15
  - data_completeness_confidence: 15
Routing tiers:
  - HOT:  Lscore >= 75  -> proceed to Drafting & Human Review
  - WARM: 50 <= Lscore < 75 -> manual-review queue
  - COLD: Lscore < 50   -> early stop & archive
"""

from __future__ import annotations

from app.config import get_settings
from app.schemas import FactorScoreResponse, ScoringFactorLLM

DEFAULT_WEIGHTS: dict[str, int] = {
    "industry_category_match": 25,
    "pain_point_relevance": 25,
    "company_size_region_fit": 20,
    "decision_maker_availability": 15,
    "data_completeness_confidence": 15,
}

FACTOR_LABELS: dict[str, str] = {
    "industry_category_match": "Industry and category match",
    "pain_point_relevance": "Pain-point relevance",
    "company_size_region_fit": "Company size and region fit",
    "decision_maker_availability": "Decision-maker availability",
    "data_completeness_confidence": "Data completeness and confidence",
}


def resolve_weights(custom_weights: dict[str, int] | None = None) -> dict[str, int]:
    settings = get_settings()
    weights = dict(custom_weights or settings.default_scoring_weights or DEFAULT_WEIGHTS)
    missing = set(DEFAULT_WEIGHTS.keys()) - set(weights.keys())
    if missing:
        raise ValueError(f"Missing scoring factors: {sorted(missing)}")
    total = sum(weights.values())
    if total != 100:
        raise ValueError(f"Scoring weights must sum to 100 (got {total}).")
    return weights


def classify_tier(score: float, hot_threshold: int | None = None, warm_threshold: int | None = None) -> str:
    settings = get_settings()
    hot = settings.score_hot_threshold if hot_threshold is None else hot_threshold
    warm = settings.score_warm_threshold if warm_threshold is None else warm_threshold
    if score >= hot:
        return "HOT"
    if score >= warm:
        return "WARM"
    return "COLD"


def compute_weighted_score(
    factor_values: list[ScoringFactorLLM],
    custom_weights: dict[str, int] | None = None,
    hot_threshold: int | None = None,
    warm_threshold: int | None = None,
) -> tuple[float, str, list[FactorScoreResponse]]:
    """Compute deterministic weighted score, tier, and factor-wise explainable breakdown."""
    weights = resolve_weights(custom_weights)
    by_factor = {f.factor: f for f in factor_values}
    breakdown: list[FactorScoreResponse] = []
    total = 0.0

    for key, weight in weights.items():
        item = by_factor.get(key)
        norm = max(0.0, min(1.0, float(item.normalizedValue))) if item else 0.0
        pts = round(weight * norm, 2)
        total += pts
        breakdown.append(
            FactorScoreResponse(
                factor=key,
                weight=weight,
                normalizedValue=round(norm, 3),
                weightedPoints=pts,
                rationale=item.rationale if item else "Insufficient evidence retrieved for this factor.",
                evidenceQuotes=list(item.evidenceQuotes) if item else [],
                sourceUrls=list(item.sourceUrls) if item else [],
            )
        )

    score = round(min(100.0, max(0.0, total)), 2)
    tier = classify_tier(score, hot_threshold=hot_threshold, warm_threshold=warm_threshold)
    return score, tier, breakdown
