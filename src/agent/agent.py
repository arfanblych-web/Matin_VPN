from __future__ import annotations

import json
import os
from dataclasses import dataclass

from src.rag.ingest import redact_secrets
from src.rag.retriever import Retrieved, Retriever
from src.tools.config import inspect_config

@dataclass
class AgentAnswer:
    answer: str
    sources: list[str]
    review_notes: list[str]
    retrieved: list[Retrieved]

class VPNExpertAgent:
    def __init__(self, llm, retriever: Retriever, top_k: int | None = None):
        self.llm = llm
        self.retriever = retriever
        self.top_k = top_k or int(os.getenv("RAG_TOP_K", "5"))

    def answer(self, question: str, use_rag: bool = True,
               config_path: str | None = None) -> AgentAnswer:
        safe_question = redact_secrets(question)
        analysis = self.llm.chat([
            {"role": "system", "content": "Analyze the user's VPN/sing-box question. Return concise JSON with intent, needed_sources (boolean), and needed_tool (inspect_config or none). Do not answer yet."},
            {"role": "user", "content": safe_question},
        ])
        try:
            plan = json.loads(analysis)
        except json.JSONDecodeError:
            plan = {"needed_sources": use_rag, "needed_tool": "none"}
        retrieved = self.retriever.search(safe_question, self.top_k) if use_rag and plan.get("needed_sources", True) else []
        evidence = "\\n\\n".join(f"[{item.source}] {item.text}" for item in retrieved) or "No local evidence retrieved."
        tool_result = None
        if config_path and plan.get("needed_tool") == "inspect_config":
            tool_result = inspect_config(config_path)
        if tool_result is not None:
            evidence += "\\n\\n[tool: inspect_config] " + json.dumps(tool_result, ensure_ascii=False)
        draft = self.llm.chat([
            {"role": "system", "content": "You are a Persian-first technical specialist for the Matin VPN Android app and sing-box profiles. Answer only from supplied evidence and general clearly-labelled technical reasoning. Never invent credentials or claim a live tunnel works. Say when evidence is insufficient. Separate documented facts from hypotheses and device checks. Keep secrets redacted."},
            {"role": "user", "content": f"Question: {safe_question}\\n\\nEvidence:\\n{evidence}\\n\\nTool plan: {plan}\\nWrite a concise, actionable draft and cite source filenames inline."},
        ])
        review = self.llm.chat([
            {"role": "system", "content": "Review the draft against the evidence. Remove or qualify unsupported factual claims. Never add facts. Return the corrected answer followed by a short 'بازبینی:' note if evidence is incomplete."},
            {"role": "user", "content": f"Draft:\\n{draft}\\n\\nEvidence:\\n{evidence}"},
        ])
        sources = list(dict.fromkeys(item.source for item in retrieved))
        notes = [] if retrieved or tool_result else ["No local source was retrieved; verify technical claims against project documentation."]
        return AgentAnswer(review.strip(), sources, notes, retrieved)

    def answer_raw(self, question: str) -> str:
        safe_question = redact_secrets(question)
        return self.llm.chat([
            {"role": "system", "content": "Answer the VPN/sing-box question directly without retrieval. Be accurate and admit uncertainty."},
            {"role": "user", "content": safe_question},
        ])
