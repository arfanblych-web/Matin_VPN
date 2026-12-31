from src.agent.agent import VPNExpertAgent
from src.rag.ingest import chunk_text
from src.rag.retriever import Retriever

class FakeLLM:
    def __init__(self):
        self.calls = 0
    def chat(self, messages, temperature=0.1):
        self.calls += 1
        if self.calls == 1:
            return '{"needed_sources": true, "needed_tool": "none"}'
        if self.calls == 2:
            return "بر اساس README، VLESS و VMess پشتیبانی اولیه دارند."
        return "بر اساس README، VLESS و VMess پشتیبانی اولیه دارند."

def test_agent_uses_retrieval_and_review():
    agent = VPNExpertAgent(FakeLLM(), Retriever(chunk_text("VLESS and VMess are supported.", "README.md")))
    result = agent.answer("کدام پروتکل‌ها پشتیبانی می‌شوند؟")
    assert "README.md" in result.sources
    assert result.answer
