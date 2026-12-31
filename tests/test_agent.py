from src.agent.agent import VPNExpertAgent
from src.rag.ingest import chunk_text
from src.rag.retriever import Retriever

class FakeLLM:
    def __init__(self):
        self.calls = 0
        self.messages = []

    def chat(self, messages, temperature=0.1):
        self.calls += 1
        self.messages.extend(messages)
        if self.calls == 1:
            return '{"needed_sources": true, "needed_tool": "none"}'
        if self.calls == 2:
            return "بر اساس README، VLESS و VMess پشتیبانی اولیه دارند."
        return "بر اساس README، VLESS و VMess پشتیبانی اولیه دارند."

def test_agent_uses_retrieval_and_review():
    llm = FakeLLM()
    agent = VPNExpertAgent(llm, Retriever(chunk_text("VLESS and VMess are supported.", "README.md")))
    result = agent.answer("کدام پروتکل‌ها پشتیبانی می‌شوند؟")
    assert "README.md" in result.sources
    assert result.answer

def test_agent_redacts_secrets_before_model_calls():
    llm = FakeLLM()
    agent = VPNExpertAgent(llm, Retriever(chunk_text("VPN profile documentation.", "README.md")))
    agent.answer("این پروفایل password=private123 را بررسی کن")
    sent_text = " ".join(message["content"] for message in llm.messages)
    assert "private123" not in sent_text
    assert "[REDACTED]" in sent_text
