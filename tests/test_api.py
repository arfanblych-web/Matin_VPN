from fastapi.testclient import TestClient

from src.api.app import create_app


class FakeResult:
    def __init__(self):
        self.answer = "پاسخ مستند آزمایشی"
        self.sources = ["guide.md"]
        self.review_notes = []


class FakeAgent:
    def answer(self, question):
        assert question == "این یک سؤال آزمایشی است؟"
        return FakeResult()


def test_health_is_public():
    client = TestClient(create_app(agent=FakeAgent(), api_token="test-secret"))
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"


def test_ask_requires_api_key():
    client = TestClient(create_app(agent=FakeAgent(), api_token="test-secret"))
    response = client.post("/v1/ask", json={"question": "این یک سؤال آزمایشی است؟"})
    assert response.status_code == 401


def test_ask_returns_sources_with_valid_key():
    client = TestClient(create_app(agent=FakeAgent(), api_token="test-secret"))
    response = client.post(
        "/v1/ask",
        headers={"X-API-Key": "test-secret"},
        json={"question": "این یک سؤال آزمایشی است؟"},
    )
    assert response.status_code == 200
    assert response.json()["sources"] == ["guide.md"]


def test_ask_rejects_oversized_question():
    client = TestClient(create_app(agent=FakeAgent(), api_token="test-secret"))
    response = client.post(
        "/v1/ask",
        headers={"X-API-Key": "test-secret"},
        json={"question": "x" * 2001},
    )
    assert response.status_code == 422


def test_missing_server_token_fails_closed():
    client = TestClient(create_app(agent=FakeAgent(), api_token=""))
    response = client.post("/v1/ask", json={"question": "سؤال تستی"})
    assert response.status_code == 503
