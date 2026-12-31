from __future__ import annotations

import json
from dataclasses import dataclass
from src.rag.retriever import Retriever, Retrieved

@dataclass
class AgentAnswer:
    answer: str
    sources: list[str]
    review_notes: list[str]
    retrieved: list[Retrieved]

class VPNExpertAgent:
    def __init__(self, llm, retriever: Retriever, top_k: int = 5):
        self.llm = llm
        self.retriever = retriever
        self.top_k = top_k

    def answer(self, question: str, use_rag: bool = True) -> AgentAnswer:
        analysis = self.llm.chat([
            {"role": "system", "content": "Analyze the user's VPN/sing-box question. Return concise JSON with intent, needed_sources (boolean), and needed_tool (inspect_config or none). Do not answer yet."},
            {"role": "user", "content": question},
        ])
        try:
            plan = json.loads(analysis)
        except json.JSONDecodeError:
            plan = {"needed_sources": use_rag, "needed_tool": "none"}
        retrieved = self.retriever.search(question, self.top_k) if use_rag and plan.get("needed_sources", True) else []
        evidence = "\n\n".join(f"[{item.source}] {item.text}" for item in retrieved) or "No local evidence retrieved."
        draft = self.llm.chat([
            {"role": "system", "content": "You are a Persian-first technical specialist for the Matin VPN Android app and sing-box profiles. Answer only from supplied evidence and general clearly-labelled technical reasoning. Never invent credentials or claim a live tunnel works. Say when evidence is insufficient. Separate documented facts from hypotheses and device checks. Keep secrets redacted."},
            {"role": "user", "content": f"Question: {question}\n\nEvidence:\n{evidence}\n\nTool plan: {plan}\nWrite a concise, actionable draft and cite source filenames inline."},
        ])
        review = self.llm.chat([
            {"role": "system", "content": "Review the draft against the evidence. Remove or qualify unsupported factual claims. Never add facts. Return the corrected answer followed by a short 'بازبینی:' note if evidence is incomplete."},
            {"role": "user", "content": f"Draft:\n{draft}\n\nEvidence:\n{evidence}"},
        ])
        sources = list(dict.fromkeys(item.source for item in retrieved))
        notes = [] if retrieved else ["No local source was retrieved; verify technical claims against project documentation."]
        return AgentAnswer(review.strip(), sources, notes, retrieved)

    def answer_raw(self, question: str) -> str:
        return self.llm.chat([
            {"role": "system", "content": "Answer the VPN/sing-box question directly without retrieval. Be accurate and admit uncertainty."},
            {"role": "user", "content": question},
        ])
