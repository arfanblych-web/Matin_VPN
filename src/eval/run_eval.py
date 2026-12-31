from __future__ import annotations

import argparse
import json
from pathlib import Path

from dotenv import load_dotenv

from src.agent.agent import VPNExpertAgent
from src.agent.llm import OpenAICompatibleClient
from src.eval.score import token_f1
from src.rag.ingest import load_data
from src.rag.retriever import Retriever

def main() -> None:
    load_dotenv()
    parser = argparse.ArgumentParser(description="Compare raw LLM answers with RAG agent answers.")
    parser.add_argument("--questions", default="src/eval/questions.json")
    parser.add_argument("--data", default="data")
    args = parser.parse_args()
    questions = json.loads(Path(args.questions).read_text(encoding="utf-8"))
    agent = VPNExpertAgent(OpenAICompatibleClient(), Retriever(load_data(args.data)))
    raw_scores, rag_scores = [], []
    for item in questions:
        raw = agent.answer_raw(item["question"])
        grounded = agent.answer(item["question"], use_rag=True)
        raw_scores.append(token_f1(raw, item["reference"]))
        rag_scores.append(token_f1(grounded.answer, item["reference"]))
        print(f'{item["id"]}: raw={raw_scores[-1]:.3f} rag={rag_scores[-1]:.3f} sources={grounded.sources}')
    mean = lambda values: sum(values) / len(values) if values else 0.0
    print(f"\nRaw mean token-F1: {mean(raw_scores):.3f}")
    print(f"RAG mean token-F1: {mean(rag_scores):.3f}")
    print(f"Delta: {mean(rag_scores) - mean(raw_scores):+.3f}")

if __name__ == "__main__":
    main()
