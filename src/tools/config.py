from __future__ import annotations

import json
from pathlib import Path
from typing import Any

SUPPORTED_PROTOCOLS = {"vless", "vmess", "shadowsocks"}
SUPPORTED_TRANSPORTS = {"tcp", "ws", "grpc", "httpupgrade"}

def inspect_config(path: str | Path) -> dict[str, Any]:
    """Read-only structural checks for JSON sing-box configurations."""
    file_path = Path(path)
    try:
        data = json.loads(file_path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        return {"ok": False, "issues": [f"Cannot read valid JSON: {type(exc).__name__}"]}
    issues: list[str] = []
    if not isinstance(data, dict):
        return {"ok": False, "issues": ["Root must be a JSON object."]}
    if not isinstance(data.get("outbounds", []), list):
        issues.append("'outbounds' must be an array.")
    else:
        for index, outbound in enumerate(data.get("outbounds", [])):
            if not isinstance(outbound, dict):
                issues.append(f"Outbound #{index} must be an object.")
                continue
            protocol = outbound.get("type")
            if protocol and protocol not in SUPPORTED_PROTOCOLS and protocol not in {"direct", "block", "dns"}:
                issues.append(f"Outbound #{index} uses an unrecognized type: {protocol}.")
            transport = outbound.get("transport", {})
            if isinstance(transport, dict) and transport.get("type") and transport["type"] not in SUPPORTED_TRANSPORTS:
                issues.append(f"Outbound #{index} uses a transport not covered by this starter: {transport['type']}.")
    if "inbounds" in data and not isinstance(data["inbounds"], list):
        issues.append("'inbounds' must be an array.")
    return {"ok": not issues, "issues": issues or ["Basic JSON structure looks valid; runtime compatibility is not verified."]}

def available_tools() -> list[str]:
    return ["inspect_config"]
