from __future__ import annotations

import argparse

from src.agent.agent import VPNExpertAgent
from src.agent.llm import OpenAICompatibleClient
from src.rag.ingest import load_data
from src.rag.retriever import Retriever

def main() -> None:
    parser = argparse.ArgumentParser(description="Ask the Matin VPN specialist AI.")
    parser.add_argument("question", help="Question in Persian or English.")
    parser.add_argument("--data", default="data", help="Local knowledge directory.")
    parser.add_argument("--config", help="Optional local sing-box JSON file for structural inspection.")
    args = parser.parse_args()

    agent = VPNExpertAgent(OpenAICompatibleClient(), Retriever(load_data(args.data)))
    result = agent.answer(args.question, config_path=args.config)
    print(result.answer)
    if result.sources:
        print("\nمنابع:")
        for source in result.sources:
            print(f"- {source}")
    for note in result.review_notes:
        print(f"یادداشت: {note}")

if __name__ == "__main__":
    main()
