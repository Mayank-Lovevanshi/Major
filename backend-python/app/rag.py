"""Hybrid RAG pipeline combining FAISS dense search + BM25 sparse search (Sec. 4.3).

Supports:
- Semantic chunking into 256-512 token passages with 50-token overlap.
- Dense retrieval via FAISS (cosine similarity over normalized Sentence-Transformer/LLM embeddings).
- Sparse lexical retrieval via BM25Okapi.
- Hybrid fusion:
    Shyb(q, d) = alpha * cos(eq, ed) + (1 - alpha) * BM25norm(q, d)
  OR Reciprocal Rank Fusion (RRF).
"""

from __future__ import annotations

import re
from dataclasses import dataclass
from typing import Optional

import numpy as np

from app.config import get_settings
from app.llm import embed_texts

_SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?])\s+")
_WORD_RE = re.compile(r"[a-zA-Z0-9]+")


@dataclass
class TextChunk:
    text: str
    source_url: str
    chunk_index: int


@dataclass
class RetrievedChunk:
    text: str
    source_url: str
    score: float
    dense_score: float
    bm25_score: float


def _tokenize_words(text: str) -> list[str]:
    return [t.lower() for t in _WORD_RE.findall(text)]


def semantic_chunk_text(
    text: str,
    source_url: str,
    min_tokens: int | None = None,
    max_tokens: int | None = None,
    overlap_tokens: int | None = None,
) -> list[TextChunk]:
    """Split text along sentence boundaries into 256-512 token chunks with 50-token overlap."""
    settings = get_settings()
    _min = settings.rag_chunk_min_tokens if min_tokens is None else min_tokens
    _max = settings.rag_chunk_max_tokens if max_tokens is None else max_tokens
    _overlap = settings.rag_chunk_overlap_tokens if overlap_tokens is None else overlap_tokens

    cleaned = (text or "").strip()
    if not cleaned:
        return []

    sentences = _SENTENCE_SPLIT_RE.split(cleaned)
    chunks: list[TextChunk] = []
    buffer_words: list[str] = []
    chunk_idx = 0

    for sent in sentences:
        sent_words = sent.split()
        if not sent_words:
            continue

        if len(buffer_words) + len(sent_words) > _max and buffer_words:
            chunk_text = " ".join(buffer_words)
            chunks.append(TextChunk(text=chunk_text, source_url=source_url, chunk_index=chunk_idx))
            chunk_idx += 1
            tail = buffer_words[-_overlap:] if _overlap > 0 else []
            buffer_words = list(tail)

        buffer_words.extend(sent_words)

        # Split exceptionally long single sentences safely
        while len(buffer_words) > _max:
            piece = buffer_words[:_max]
            chunks.append(TextChunk(text=" ".join(piece), source_url=source_url, chunk_index=chunk_idx))
            chunk_idx += 1
            step = max(1, _max - _overlap)
            buffer_words = buffer_words[step:]

    if buffer_words:
        # Merge trailing tiny fragment if safe, otherwise emit as last chunk
        if chunks and len(buffer_words) < _min and len(chunks[-1].text.split()) + len(buffer_words) <= _max:
            chunks[-1] = TextChunk(
                text=f"{chunks[-1].text} {' '.join(buffer_words)}",
                source_url=source_url,
                chunk_index=chunks[-1].chunk_index,
            )
        else:
            chunks.append(TextChunk(text=" ".join(buffer_words), source_url=source_url, chunk_index=chunk_idx))

    return chunks


def min_max_normalize(scores: list[float]) -> list[float]:
    if not scores:
        return []
    lo, hi = min(scores), max(scores)
    if hi - lo <= 1e-12:
        return [1.0 if s > 0 else 0.0 for s in scores]
    return [(s - lo) / (hi - lo) for s in scores]


def hybrid_score_fusion(
    dense_scores: list[float],
    bm25_scores: list[float],
    alpha: float = 0.6,
) -> list[float]:
    """Shyb(q, d) = alpha * cos(eq, ed) + (1 - alpha) * BM25norm(q, d)."""
    bm25_norm = min_max_normalize(bm25_scores)
    return [alpha * d + (1.0 - alpha) * b for d, b in zip(dense_scores, bm25_norm)]


def reciprocal_rank_fusion(
    dense_scores: list[float],
    bm25_scores: list[float],
    k: int = 60,
) -> list[float]:
    """Reciprocal Rank Fusion (RRF) combining dense and sparse rankings."""
    n = len(dense_scores)
    dense_order = sorted(range(n), key=lambda i: dense_scores[i], reverse=True)
    bm25_order = sorted(range(n), key=lambda i: bm25_scores[i], reverse=True)

    dense_rank = {idx: rank + 1 for rank, idx in enumerate(dense_order)}
    bm25_rank = {idx: rank + 1 for rank, idx in enumerate(bm25_order)}

    return [(1.0 / (k + dense_rank[i])) + (1.0 / (k + bm25_rank[i])) for i in range(n)]


class HybridRetriever:
    """Per-company hybrid FAISS (dense) + BM25 (sparse) retrieval index."""

    def __init__(self, chunks: list[TextChunk], vectors: Optional[np.ndarray] = None):
        self.chunks = chunks
        self._faiss_index = None
        self._bm25 = None

        if not chunks:
            return

        # Build BM25 sparse index
        try:
            from rank_bm25 import BM25Okapi

            tokenized = [_tokenize_words(c.text) for c in chunks]
            self._bm25 = BM25Okapi(tokenized)
        except Exception:
            self._bm25 = None

        # Build FAISS dense index (inner product over L2-normalized vectors == cosine similarity)
        if vectors is None:
            raw_vecs = embed_texts([c.text for c in chunks])
            vectors = np.array(raw_vecs, dtype="float32")
        if vectors.size > 0:
            import faiss

            faiss.normalize_L2(vectors)
            index = faiss.IndexFlatIP(vectors.shape[1])
            index.add(vectors)
            self._faiss_index = index

    @classmethod
    def from_pages(cls, pages: list[dict], min_tokens: int | None = None, max_tokens: int | None = None) -> "HybridRetriever":
        all_chunks: list[TextChunk] = []
        for page in pages:
            text = page.get("text", "")
            url = page.get("url", "")
            all_chunks.extend(semantic_chunk_text(text, url, min_tokens=min_tokens, max_tokens=max_tokens))
        return cls(all_chunks)

    def retrieve(self, query: str, top_k: int | None = None, use_rrf: bool | None = None) -> list[RetrievedChunk]:
        if not self.chunks or not query.strip():
            return []

        settings = get_settings()
        k = settings.rag_top_k if top_k is None else top_k
        rrf = settings.use_rrf if use_rrf is None else use_rrf
        n = len(self.chunks)

        # Dense scores via FAISS
        dense_scores = [0.0] * n
        if self._faiss_index is not None:
            q_vec = np.array(embed_texts([query]), dtype="float32")
            import faiss

            faiss.normalize_L2(q_vec)
            scores, indices = self._faiss_index.search(q_vec, n)
            for s, idx in zip(scores[0], indices[0]):
                if 0 <= idx < n:
                    dense_scores[idx] = float(s)

        # Sparse lexical scores via BM25
        bm25_scores = [0.0] * n
        if self._bm25 is not None:
            bm25_scores = [float(s) for s in self._bm25.get_scores(_tokenize_words(query))]

        combined = (
            reciprocal_rank_fusion(dense_scores, bm25_scores)
            if rrf
            else hybrid_score_fusion(dense_scores, bm25_scores, alpha=settings.rag_hybrid_alpha)
        )

        ranked_indices = sorted(range(n), key=lambda i: combined[i], reverse=True)[:k]
        return [
            RetrievedChunk(
                text=self.chunks[i].text,
                source_url=self.chunks[i].source_url,
                score=float(combined[i]),
                dense_score=float(dense_scores[i]),
                bm25_score=float(bm25_scores[i]),
            )
            for i in ranked_indices
        ]
