from __future__ import annotations

from dataclasses import dataclass

from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity

from src.rag.ingest import Chunk


def expand_query(query: str) -> str:
    """Add lightweight English equivalents for common Persian VPN terms."""
    expanded = [query]
    equivalents = {
        "پروتکل": "protocol protocols",
        "پشتیبانی": "support supported supports",
        "اتصال": "connection connect connected",
        "سرور": "server servers",
        "خطا": "error failure issue",
        "سرعت": "speed latency",
        "رمز": "password credential",
    }
    for persian, english in equivalents.items():
        if persian in query:
            expanded.append(english)
    return " ".join(expanded)

@dataclass(frozen=True)
class Retrieved:
    text: str
    source: str
    score: float

class Retriever:
    def __init__(self, chunks: list[Chunk]):
        self.chunks = chunks
        self.vectorizer = TfidfVectorizer(ngram_range=(1, 2), strip_accents="unicode")
        self.matrix = None
        if chunks:
            try:
                self.matrix = self.vectorizer.fit_transform([chunk.text for chunk in chunks])
            except ValueError:
                # A corpus containing only punctuation or redaction markers has no vocabulary.
                self.matrix = None

    def search(self, query: str, top_k: int = 5) -> list[Retrieved]:
        if not query.strip() or top_k <= 0 or self.matrix is None:
            return []
        try:
            query_vec = self.vectorizer.transform([expand_query(query)])
        except ValueError:
            return []
        scores = cosine_similarity(query_vec, self.matrix).ravel()
        ranked = sorted(enumerate(scores), key=lambda item: item[1], reverse=True)
        return [Retrieved(self.chunks[i].text, self.chunks[i].source, float(score))
                for i, score in ranked[:top_k] if score > 0]
