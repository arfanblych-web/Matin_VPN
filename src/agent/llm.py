from __future__ import annotations

import os

import requests
from dotenv import load_dotenv

load_dotenv()

class OpenAICompatibleClient:
    """Works with Ollama's /v1 endpoint or another OpenAI-compatible chat API."""
    def __init__(self, base_url: str | None = None, api_key: str | None = None,
                 model: str | None = None, timeout: int | None = None):
        self.base_url = (base_url or os.getenv("LLM_BASE_URL", "http://localhost:11434/v1")).rstrip("/")
        self.api_key = api_key or os.getenv("LLM_API_KEY", "ollama")
        self.model = model or os.getenv("LLM_MODEL", "qwen2.5:7b")
        self.timeout = timeout or int(os.getenv("LLM_TIMEOUT", "60"))

    def chat(self, messages: list[dict[str, str]], temperature: float = 0.1) -> str:
        response = requests.post(
            f"{self.base_url}/chat/completions",
            headers={"Authorization": f"Bearer {self.api_key}"},
            json={"model": self.model, "messages": messages, "temperature": temperature},
            timeout=self.timeout,
        )
        response.raise_for_status()
        payload = response.json()
        return payload["choices"][0]["message"]["content"]
