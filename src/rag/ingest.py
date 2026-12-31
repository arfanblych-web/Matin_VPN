from __future__ import annotations

import json
import re
from dataclasses import dataclass
from pathlib import Path

SUPPORTED = {".md", ".txt", ".json", ".yaml", ".yml", ".toml", ".ini", ".conf", ".log", ".pdf"}
SECRET_PATTERNS = [
    (re.compile(r"(?i)(uuid|password|passwd|private[_ -]?key|token|secret)(\\s*[:=]\\s*)[^\\s,;]+"), r"\\1\\2[REDACTED]"),
    (re.compile(r"(?i)(vless|vmess|ss)://[^\\s]+"), r"[REDACTED_SUBSCRIPTION_LINK]"),
    (re.compile(r"(?i)([?&](?:pbk|password|token|uuid|security)=)[^&\\s]+"), r"\\1[REDACTED]"),
]

@dataclass(frozen=True)
class Chunk:
    text: str
    source: str
    index: int

def redact_secrets(text: str) -> str:
    for pattern, replacement in SECRET_PATTERNS:
        text = pattern.sub(replacement, text)
    return text

def read_document(path: Path) -> str:
    if path.suffix.lower() == ".pdf":
        from pypdf import PdfReader
        return "\n".join(page.extract_text() or "" for page in PdfReader(str(path)).pages)
    raw = path.read_text(encoding="utf-8", errors="replace")
    if path.suffix.lower() == ".json":
        try:
            return json.dumps(json.loads(raw), ensure_ascii=False, indent=2)
        except json.JSONDecodeError:
            return raw
    return raw

def chunk_text(text: str, source: str, chunk_size: int = 900, overlap: int = 140) -> list[Chunk]:
    if chunk_size <= 0 or overlap < 0 or overlap >= chunk_size:
        raise ValueError("chunk_size must be positive and overlap smaller than chunk_size")
    clean = redact_secrets(text).strip()
    chunks: list[Chunk] = []
    start = 0
    while start < len(clean):
        end = min(start + chunk_size, len(clean))
        if end < len(clean):
            boundary = clean.rfind("\n", start, end)
            if boundary > start + chunk_size // 2:
                end = boundary
        piece = clean[start:end].strip()
        if piece:
            chunks.append(Chunk(piece, source, len(chunks)))
        if end >= len(clean):
            break
        start = max(end - overlap, start + 1)
    return chunks

def load_data(data_dir: str | Path) -> list[Chunk]:
    root = Path(data_dir)
    if not root.exists():
        return []
    result: list[Chunk] = []
    for path in sorted(p for p in root.rglob("*") if p.is_file() and p.suffix.lower() in SUPPORTED):
        try:
            result.extend(chunk_text(read_document(path), str(path.relative_to(root))))
        except (OSError, ValueError):
            continue
    return result
