from src.rag.ingest import chunk_text, redact_secrets
from src.rag.retriever import Retriever

def test_chunk_text_preserves_source_and_overlap():
    chunks = chunk_text("الف" * 700, "guide.md", chunk_size=300, overlap=30)
    assert len(chunks) > 1
    assert all(chunk.source == "guide.md" for chunk in chunks)

def test_secret_redaction():
    text = redact_secrets("password=abc123 and vless://secret-link")
    assert "abc123" not in text
    assert "secret-link" not in text

def test_retriever_returns_source():
    chunks = chunk_text("VLESS supports WebSocket transport.", "README.md")
    results = Retriever(chunks).search("VLESS WebSocket")
    assert results and results[0].source == "README.md"

def test_chunk_text_rejects_invalid_overlap():
    import pytest

    with pytest.raises(ValueError):
        chunk_text("text", "guide.md", chunk_size=10, overlap=10)

def test_retriever_handles_documents_without_searchable_words():
    chunks = chunk_text("!!! ???", "empty.md")
    assert Retriever(chunks).search("anything") == []
