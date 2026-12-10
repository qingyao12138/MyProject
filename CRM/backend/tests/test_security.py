"""P5 安全审计回归用例：限速/上传限制/权限收紧/时序平滑/webhook 协议。"""

import io

import pytest

from app.core import rate_limit
from app.core.security import verify_password_or_dummy
from tests.conftest import auth_header, make_user


def test_login_rate_limit_blocks_bruteforce(client):
    """连续输错密码触发限速（只计失败；用独立用户名避免影响他用例）。"""
    rate_limit.reset()
    for _ in range(10):
        client.post("/api/v1/auth/login", json={"username": "brute_target", "password": "wrong"})
    resp = client.post("/api/v1/auth/login", json={"username": "brute_target", "password": "wrong"})
    assert resp.status_code == 429  # 黑盒 BUG-19：标准 429
    assert "频繁" in resp.json()["message"]
    rate_limit.reset()


def test_rate_limit_only_counts_failures():
    rate_limit.reset()
    for _ in range(5):
        rate_limit.record_failure("t1", 60)  # 5 次失败
    with pytest.raises(Exception):
        rate_limit.ensure_not_blocked("t1", limit=5, window_seconds=60)
    # 换 key 不受影响
    rate_limit.ensure_not_blocked("t2", limit=5, window_seconds=60)
    rate_limit.reset()


def test_successful_login_not_counted(client):
    """成功登录不计入限速（回归：早前版本把成功也算，锁死正常使用）。"""
    rate_limit.reset()
    for _ in range(12):
        resp = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"})
        assert resp.status_code == 200


def test_password_min_length_8(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.post(
        "/api/v1/users",
        json={"username": "weak1", "password": "123456", "name": "弱密码", "role": "sales"},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 422


def test_upload_size_limit(client):
    _, token = make_user(client)
    big = b"x" * (11 * 1024 * 1024)  # 超过 10MB
    resp = client.post(
        "/api/v1/leads/import?confirm=false",
        files={"file": ("big.csv", io.BytesIO(big), "text/csv")},
        headers=auth_header(token),
    )
    assert resp.status_code == 400
    assert "10MB" in resp.json()["message"]


def test_automation_runs_hidden_from_sales(client):
    _, token = make_user(client, role="sales")
    resp = client.get("/api/v1/automation/runs", headers=auth_header(token))
    assert resp.status_code == 404


def test_timing_equalizer_no_user_enumeration():
    assert verify_password_or_dummy("whatever", None) is False
    assert verify_password_or_dummy("admin123", None) is False


def test_webhook_rejects_non_https():
    from app.automation.dsl import _post_webhook

    result = _post_webhook("http://internal.host/hook", {"x": 1}, dry_run=False)
    assert result["ok"] is False and "https" in result["error"]
    ok = _post_webhook("https://qyapi.weixin.qq.com/x", {"x": 1}, dry_run=True)
    assert ok["dry_run"] is True


def test_cors_not_wildcard():
    """CORS 中间件只允许配置来源（回归：禁止 *）。"""
    from app.core.config import get_settings

    origins = get_settings().ALLOWED_ORIGINS
    assert "*" not in origins
