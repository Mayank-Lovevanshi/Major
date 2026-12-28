"""Application settings loaded from environment variables via Pydantic."""

from functools import lru_cache
from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=(".env", "../.env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "LeadScout AI"
    app_env: str = "development"

    # Database: SQLite for local dev, PostgreSQL (with JSONB + GIN) for production
    database_url: str = "sqlite:///./leadscout.db"

    # Auth / JWT
    jwt_secret: str = "change-this-development-secret-to-a-long-random-value-at-least-64-chars"
    jwt_algorithm: str = "HS256"
    jwt_expiration_minutes: int = 1440

    # LLM Providers (gemini | openai | claude | openai-compatible)
    llm_provider: str = "gemini"
    llm_model: str = "gemini-2.5-flash"
    llm_api_key: str = ""
    llm_base_url: str = ""
    gemini_api_key: str = ""
    openai_api_key: str = ""
    anthropic_api_key: str = ""

    # Hybrid RAG settings (256-512 token semantic chunks, 50-token overlap)
    embedding_provider: str = "sentence-transformers"
    embedding_model: str = "all-MiniLM-L6-v2"
    rag_chunk_min_tokens: int = 256
    rag_chunk_max_tokens: int = 512
    rag_chunk_overlap_tokens: int = 50
    rag_hybrid_alpha: float = Field(default=0.6, ge=0.0, le=1.0)
    rag_top_k: int = Field(default=5, ge=1, le=20)
    use_rrf: bool = True

    # Search Providers (google_cse | serpapi | tavily | serper)
    search_provider: str = "tavily"
    google_cse_api_key: str = ""
    google_cse_cx: str = ""
    serpapi_api_key: str = ""
    tavily_api_key: str = ""
    serper_api_key: str = ""

    # Extraction & Security
    research_timeout_seconds: int = 10
    research_max_retries: int = 3
    research_retry_backoff_seconds: float = 0.5
    research_domain_delay_seconds: float = 1.0
    research_max_pages: int = 6
    enable_playwright: bool = True
    enable_llm_judge: bool = True

    # Explainable 5-factor scoring defaults (sum = 100)
    score_weight_industry: int = 25
    score_weight_pain_point: int = 25
    score_weight_firmographic: int = 20
    score_weight_decision_maker: int = 15
    score_weight_data_completeness: int = 15
    score_hot_threshold: int = 75
    score_warm_threshold: int = 50

    # CORS & Redis
    cors_origins: str = "http://localhost:5173,http://127.0.0.1:5173,http://localhost:3000,http://127.0.0.1:3000"
    redis_url: str = "redis://localhost:6379/0"

    @property
    def is_postgres(self) -> bool:
        return self.database_url.startswith("postgresql")

    @property
    def cors_origin_list(self) -> list[str]:
        return [o.strip() for o in self.cors_origins.split(",") if o.strip()]

    @property
    def default_scoring_weights(self) -> dict[str, int]:
        return {
            "industry_category_match": self.score_weight_industry,
            "pain_point_relevance": self.score_weight_pain_point,
            "company_size_region_fit": self.score_weight_firmographic,
            "decision_maker_availability": self.score_weight_decision_maker,
            "data_completeness_confidence": self.score_weight_data_completeness,
        }


@lru_cache
def get_settings() -> Settings:
    return Settings()
