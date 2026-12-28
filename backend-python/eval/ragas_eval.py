"""RAGAS evaluation script comparing Naive Dense RAG (1024 tokens) vs LeadScout Hybrid RAG (256-512 tokens).

Metrics reported (Sec. 4.8 & 4.9, Table 16):
  - context_precision
  - context_recall
  - faithfulness
  - answer_relevancy

Usage:
    python eval/ragas_eval.py --input corpus.jsonl --output results.json
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

from app.rag import HybridRetriever, semantic_chunk_text


def relative_gain(hybrid_val: float, baseline_val: float) -> float:
    if baseline_val <= 1e-12:
        return 0.0
    return round(((hybrid_val - baseline_val) / baseline_val) * 100.0, 2)


def evaluate_with_ragas(samples: list[dict[str, Any]]) -> dict[str, Any]:
    """Run RAGAS evaluation for both naive dense-only (1024) and hybrid (256-512) configs."""
    from datasets import Dataset
    from ragas import evaluate
    from ragas.metrics import answer_relevancy, context_precision, context_recall, faithfulness

    metrics = [context_precision, context_recall, faithfulness, answer_relevancy]

    naive_rows = {"question": [], "answer": [], "contexts": [], "ground_truth": []}
    hybrid_rows = {"question": [], "answer": [], "contexts": [], "ground_truth": []}

    for s in samples:
        pages = s["pages"]
        question = s["question"]
        answer = s["answer"]
        gt = s["ground_truth"]

        # Naive baseline: fixed 1024-token chunks, dense-only
        naive_chunks = []
        for p in pages:
            naive_chunks.extend(semantic_chunk_text(p["text"], p["url"], min_tokens=512, max_tokens=1024, overlap_tokens=0))
        naive_retriever = HybridRetriever(naive_chunks)
        naive_ctx = [c.text for c in naive_retriever.retrieve(question, top_k=5, use_rrf=False)]

        # LeadScout AI: 256-512 semantic chunks, hybrid FAISS + BM25 + RRF
        hybrid_retriever = HybridRetriever.from_pages(pages, min_tokens=256, max_tokens=512)
        hybrid_ctx = [c.text for c in hybrid_retriever.retrieve(question, top_k=5, use_rrf=True)]

        naive_rows["question"].append(question)
        naive_rows["answer"].append(answer)
        naive_rows["contexts"].append(naive_ctx)
        naive_rows["ground_truth"].append(gt)

        hybrid_rows["question"].append(question)
        hybrid_rows["answer"].append(answer)
        hybrid_rows["contexts"].append(hybrid_ctx)
        hybrid_rows["ground_truth"].append(gt)

    naive_scores = dict(evaluate(Dataset.from_dict(naive_rows), metrics=metrics))
    hybrid_scores = dict(evaluate(Dataset.from_dict(hybrid_rows), metrics=metrics))

    report = {
        "naive_rag_dense_1024": naive_scores,
        "leadscout_hybrid_256_512": hybrid_scores,
        "relative_gain_percent": {
            k: relative_gain(float(hybrid_scores.get(k, 0.0)), float(naive_scores.get(k, 0.0)))
            for k in ("context_precision", "context_recall", "faithfulness", "answer_relevancy")
        },
    }
    return report


def main() -> None:
    parser = argparse.ArgumentParser(description="Run RAGAS comparison benchmark.")
    parser.add_argument("--input", required=True, help="Path to JSONL evaluation corpus.")
    parser.add_argument("--output", default="ragas_results.json", help="Output JSON report path.")
    args = parser.parse_args()

    samples = [json.loads(line) for line in Path(args.input).read_text(encoding="utf-8").splitlines() if line.strip()]
    report = evaluate_with_ragas(samples)
    Path(args.output).write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
