from src.eval.score import token_f1

def test_token_f1_perfect_and_empty():
    assert token_f1("VLESS VMess", "VLESS VMess") == 1.0
    assert token_f1("", "VLESS") == 0.0
