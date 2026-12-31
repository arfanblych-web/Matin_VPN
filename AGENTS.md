# Agent instructions

## Project scope
Build a Persian-first, evidence-grounded assistant for the Matin VPN Android client and its supported sing-box/libbox profile formats. It explains configuration files and diagnoses profile compatibility; it must not invent server credentials or claim a tunnel works without device-side verification.

## Sources and security
- Treat repository documentation and user-provided local files in `data/` as the source of truth.
- Supported ingestion: Markdown, text, JSON, YAML, TOML, INI/conf, and PDF.
- Never fetch remote subscription URLs automatically. Subscription contents must be exported by the user and placed locally in `data/`.
- Never log or echo credentials, UUIDs, private keys, passwords, subscription URLs, or full VLESS/VMess/Shadowsocks links. Redact secrets before indexing and before displaying diagnostics.
- Do not create cryptography or bypass platform/network controls. Recommend the official sing-box/libbox behavior and explicit device testing.

## Architecture
- `src/rag`: local ingestion, chunking, lexical retrieval, source metadata.
- `src/agent`: question analysis, retrieval/tool routing, generation, evidence review.
- `src/tools`: deterministic, read-only configuration inspection.
- `src/eval`: benchmark and baseline comparison.
- Keep core code testable without a running LLM; inject model clients and use mocks in tests.

## Engineering
- Python 3.11+, type hints, small functions, clear errors.
- Run `pytest` and `ruff check .` before proposing changes.
- Do not commit secrets, real subscription links, or user configuration exports.
- Answers must distinguish documented facts, likely diagnoses, and items requiring real-device verification.
