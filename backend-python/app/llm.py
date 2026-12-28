"""Abstracted LLM & embedding layer supporting Gemini, OpenAI, Claude, and Sentence-Transformers."""

from __future__ import annotations

import logging
from functools import lru_cache
from typing import Any, Optional, Type

from pydantic import BaseModel

from app.config import get_settings

logger = logging.getLogger(__name__)


def get_chat_llm(temperature: float = 0.2, provider: Optional[str] = None, model: Optional[str] = None) -> Any:
    """Return a LangChain chat model instance for Gemini, OpenAI, Claude, or OpenAI-compatible APIs."""
    settings = get_settings()
    prov = (provider or settings.llm_provider).lower()
    mdl = model or settings.llm_model

    if prov == "gemini":
        api_key = settings.gemini_api_key or settings.llm_api_key
        if not api_key:
            raise RuntimeError("GEMINI_API_KEY (or LLM_API_KEY) is not configured.")
        from langchain_google_genai import ChatGoogleGenerativeAI

        return ChatGoogleGenerativeAI(model=mdl, google_api_key=api_key, temperature=temperature)

    if prov in {"openai", "openai-compatible"}:
        api_key = settings.openai_api_key or settings.llm_api_key
        if not api_key:
            raise RuntimeError("OPENAI_API_KEY (or LLM_API_KEY) is not configured.")
        from langchain_openai import ChatOpenAI

        kwargs: dict[str, Any] = {"model": mdl, "api_key": api_key, "temperature": temperature}
        if settings.llm_base_url:
            kwargs["base_url"] = settings.llm_base_url
        return ChatOpenAI(**kwargs)

    if prov == "claude":
        api_key = settings.anthropic_api_key or settings.llm_api_key
        if not api_key:
            raise RuntimeError("ANTHROPIC_API_KEY (or LLM_API_KEY) is not configured.")
        from langchain_anthropic import ChatAnthropic

        return ChatAnthropic(model=mdl, api_key=api_key, temperature=temperature)

    raise ValueError(f"Unsupported LLM provider: {prov}")


def invoke_structured(
    schema: Type[BaseModel],
    system_prompt: str,
    human_prompt: str,
    temperature: float = 0.2,
) -> BaseModel:
    """Invoke the configured chat LLM with Pydantic structured output validation."""
    from langchain_core.prompts import ChatPromptTemplate

    llm = get_chat_llm(temperature=temperature)
    prompt = ChatPromptTemplate.from_messages([("system", "{sys}"), ("human", "{hum}")])
    chain = prompt | llm.with_structured_output(schema)
    return chain.invoke({"sys": system_prompt, "hum": human_prompt})


@lru_cache(maxsize=2)
def _load_sentence_transformer(model_name: str) -> Any:
    from sentence_transformers import SentenceTransformer

    return SentenceTransformer(model_name)


def embed_texts(texts: list[str]) -> list[list[float]]:
    """Generate dense embeddings using Sentence-Transformers or configured LLM embedding API."""
    if not texts:
        return []

    settings = get_settings()
    prov = settings.embedding_provider.lower()

    if prov in {"sentence-transformers", "sbert", "local"}:
        model = _load_sentence_transformer(settings.embedding_model)
        vectors = model.encode(texts, normalize_embeddings=True, show_progress_bar=False)
        return [vec.tolist() for vec in vectors]

    if prov == "gemini":
        api_key = settings.gemini_api_key or settings.llm_api_key
        from langchain_google_genai import GoogleGenerativeAIEmbeddings

        embedder = GoogleGenerativeAIEmbeddings(model=settings.embedding_model, google_api_key=api_key)
        return embedder.embed_documents(texts)

    if prov in {"openai", "openai-compatible"}:
        api_key = settings.openai_api_key or settings.llm_api_key
        from langchain_openai import OpenAIEmbeddings

        kwargs: dict[str, Any] = {"model": settings.embedding_model, "api_key": api_key}
        if settings.llm_base_url:
            kwargs["base_url"] = settings.llm_base_url
        embedder = OpenAIEmbeddings(**kwargs)
        return embedder.embed_documents(texts)

    raise ValueError(f"Unsupported embedding provider: {prov}")
