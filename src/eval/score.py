from __future__ import annotations

import re

def token_f1(prediction: str, reference: str) -> float:
    tokens_a = re.findall(r"\\w+", prediction.lower())
    tokens_b = re.findall(r"\\w+", reference.lower())
    if not tokens_a or not tokens_b:
        return 0.0
    from collections import Counter
    a, b = Counter(tokens_a), Counter(tokens_b)
    overlap = sum((a & b).values())
    if not overlap:
        return 0.0
    precision, recall = overlap / sum(a.values()), overlap / sum(b.values())
    return 2 * precision * recall / (precision + recall)
