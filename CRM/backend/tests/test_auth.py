"""认证与用户管理用例。"""

from tests.conftest import auth_header, make_user


def test_login_ok(client):
    resp = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"})
    assert resp.status_code == 200
    body = resp.json()
    assert body["access_token"] and body["refresh_token"]


def test_login_wrong_password(client):
    resp = client.post("/api/v1/auth/login", json={"username": "admin", "password": "wrong"})
    assert resp.status_code == 401
    assert resp.json()["code"] == "UNAUTHORIZED"


def test_me_requires_token(client):
    resp = client.get("/api/v1/auth/me")
    assert resp.status_code == 401


def test_me_returns_profile(client):
    tokens = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.get("/api/v1/auth/me", headers=auth_header(tokens["access_token"]))
    assert resp.status_code == 200
    assert resp.json()["role"] == "admin"


def test_refresh_rotates_tokens(client):
    tokens = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.post("/api/v1/auth/refresh", json={"refresh_token": tokens["refresh_token"]})
    assert resp.status_code == 200
    assert resp.json()["access_token"]


def test_change_password(client):
    tokens = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.put(
        "/api/v1/auth/me/password",
        json={"old_password": "admin123", "new_password": "newpass1"},
        headers=auth_header(tokens["access_token"]),
    )
    assert resp.status_code == 200
    resp = client.post("/api/v1/auth/login", json={"username": "admin", "password": "newpass1"})
    assert resp.status_code == 200


def test_create_user_admin_only(client):
    user, sales_token = make_user(client)
    # sales 无权建用户
    resp = client.post(
        "/api/v1/users",
        json={"username": "x1", "password": "pass123", "name": "X", "role": "sales"},
        headers=auth_header(sales_token),
    )
    assert resp.status_code in (403, 400)


def test_duplicate_username(client):
    make_user(client, username="dup1")
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.post(
        "/api/v1/users",
        json={"username": "dup1", "password": "pass12345", "name": "重复", "role": "sales"},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 409
    assert resp.json()["code"] == "DUPLICATE"


def test_admin_reset_other_user_password(client):
    """回归：管理员重置他人密码后，该用户用新密码登录、旧密码失效。"""
    user, old_token = make_user(client, username="reset_target", role="sales")
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()

    resp = client.patch(
        f"/api/v1/users/{user['id']}",
        json={"password": "BrandNew!2026"},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 200, resp.text
    assert "password" not in resp.json()  # 不回显哈希

    # 新密码登录成功
    resp = client.post("/api/v1/auth/login", json={"username": "reset_target", "password": "BrandNew!2026"})
    assert resp.status_code == 200
    # 旧密码失效
    resp = client.post("/api/v1/auth/login", json={"username": "reset_target", "password": "pass12345"})
    assert resp.status_code == 401


def test_admin_reset_password_rejects_short(client):
    """密码低于 8 位被拒（422），错误信息可读。"""
    user, _ = make_user(client, username="shortpwd", role="sales")
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.patch(
        f"/api/v1/users/{user['id']}",
        json={"password": "123456"},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 422
