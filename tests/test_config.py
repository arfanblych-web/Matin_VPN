import json

from src.tools.config import inspect_config

def test_valid_config(tmp_path):
    path = tmp_path / "config.json"
    path.write_text(json.dumps({"outbounds": [{"type": "vless"}]}), encoding="utf-8")
    assert inspect_config(path)["ok"]

def test_unknown_transport_is_reported(tmp_path):
    path = tmp_path / "config.json"
    path.write_text(json.dumps({"outbounds": [{"type": "vless", "transport": {"type": "quic"}}]}), encoding="utf-8")
    result = inspect_config(path)
    assert not result["ok"]
    assert "quic" in result["issues"][0]

def test_invalid_json_is_safe(tmp_path):
    path = tmp_path / "bad.json"
    path.write_text("{", encoding="utf-8")
    assert not inspect_config(path)["ok"]
