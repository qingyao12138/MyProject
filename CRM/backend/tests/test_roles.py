"""R15 自定义角色模板用例（角色库 / 矩阵 / 分配 / 停用 / 迁移一致性）。"""

from app.models.sys import SysUser, SysUserPermission


def login(client, username="admin", password="admin123"):
    r = client.post("/api/v1/auth/login", json={"username": username, "password": password})
    assert r.status_code == 200, r.text
    return r.json()["access_token"]


def H(token):
    return {"Authorization": f"Bearer {token}"}


def make_role(client, admin_tok, name="售前", copy_from="sales", code=None):
    body = {"name": name, "copy_from": copy_from}
    if code:
        body["code"] = code
    r = client.post("/api/v1/roles", json=body, headers=H(admin_tok))
    assert r.status_code == 200, r.text
    return r.json()


def role_matrix(client, admin_tok, role_id):
    r = client.get(f"/api/v1/roles/{role_id}/permissions", headers=H(admin_tok))
    assert r.status_code == 200, r.text
    return r.json()["permissions"]


def put_matrix(client, admin_tok, role_id, matrix):
    r = client.put(f"/api/v1/roles/{role_id}/permissions", json={"permissions": matrix}, headers=H(admin_tok))
    assert r.status_code == 200, r.text
    return r.json()


def me_perms(client, token):
    return client.get("/api/v1/auth/me", headers=H(token)).json()["permissions"]


def test_only_permission_manager_can_manage_roles(client):
    """非管理角色（销售/主管）访问角色库一律 403。"""
    sales_user, sales_tok = _mk(client, "r15_s1", "sales")
    mgr_user, mgr_tok = _mk(client, "r15_m1", "manager")
    for tok in (sales_tok, mgr_tok):
        assert client.get("/api/v1/roles", headers=H(tok)).status_code == 403
        assert client.post("/api/v1/roles", json={"name": "x"}, headers=H(tok)).status_code == 403


def _mk(client, username, role, name=None):
    from tests.conftest import make_user

    return make_user(client, username=username, role=role, name=name or username)


def test_builtin_roles_seeded_and_admin_locked(client, db):
    tok = login(client)
    roles = client.get("/api/v1/roles", headers=H(tok)).json()
    by_code = {r["code"]: r for r in roles}
    assert {"admin", "manager", "sales", "ops"} <= set(by_code)
    assert by_code["admin"]["is_locked"] is True
    assert by_code["admin"]["is_builtin"] is True
    assert by_code["sales"]["is_locked"] is False
    # 内置角色迁移后矩阵与代码模板逐键一致（防权限漂移）
    from app.services.perm_defs import BUILTIN_ROLES, flatten_template
    from app.services.perms import load_role_flat

    for item in BUILTIN_ROLES:
        assert load_role_flat(db, item["code"]) == flatten_template(item["code"])


def full_matrix(m):
    """把矩阵补全为 PERM_TREE 全键（缺失 = none），用于「行为等价」比较。"""
    from app.services.perm_defs import PERM_TREE

    return {f"{mod}.{a}": m.get(f"{mod}.{a}", "none") for mod, acts in PERM_TREE.items() for a, _ in acts}


def test_create_role_copies_matrix(client):
    tok = login(client)
    role = make_role(client, tok, name="售前", copy_from="sales")
    assert role["code"].startswith("role")
    assert role["user_count"] == 0
    sales_id = next(r["id"] for r in client.get("/api/v1/roles", headers=H(tok)).json() if r["code"] == "sales")
    # 自定义角色只落「非 none」的差异行，缺失键等价于 none——按补全后的矩阵比较
    assert full_matrix(role_matrix(client, tok, role["id"])) == full_matrix(role_matrix(client, tok, sales_id))
    # 新角色出现在分配下拉
    options = client.get("/api/v1/roles/options", headers=H(tok)).json()
    assert any(o["code"] == role["code"] for o in options)


def test_role_matrix_change_takes_effect_immediately(client):
    tok = login(client)
    role = make_role(client, tok, name="售前A")
    matrix = role_matrix(client, tok, role["id"])
    matrix["customers.read"] = "all"
    matrix["customers.update"] = "all"
    put_matrix(client, tok, role["id"], matrix)

    user, user_tok = _mk(client, "r15_u1", "sales")
    r = client.patch(f"/api/v1/users/{user['id']}", json={"role": role["code"]}, headers=H(tok))
    assert r.status_code == 200, r.text
    perms = me_perms(client, user_tok)
    assert perms["customers.read"] == "all"
    assert perms["customers.update"] == "all"


def test_personal_override_wins_over_role(client):
    tok = login(client)
    role = make_role(client, tok, name="售前B")
    user, user_tok = _mk(client, "r15_u2", "sales")
    client.patch(f"/api/v1/users/{user['id']}", json={"role": role["code"]}, headers=H(tok))
    # 角色给的是 self（复制销售），个人关掉查看
    r = client.put(
        f"/api/v1/users/{user['id']}/permissions",
        json={"permissions": {**me_perms(client, user_tok), "customers.read": "none"}},
        headers=H(tok),
    )
    assert r.status_code == 200, r.text
    assert me_perms(client, user_tok)["customers.read"] == "none"


def test_personal_diff_uses_current_role_matrix(client, db):
    """角色模板改过之后，用户保存「当前看到的矩阵」不应产生虚假个人差异。"""
    tok = login(client)
    role = make_role(client, tok, name="售前C")
    matrix = role_matrix(client, tok, role["id"])
    matrix["customers.read"] = "all"
    put_matrix(client, tok, role["id"], matrix)

    user, user_tok = _mk(client, "r15_u3", "sales")
    client.patch(f"/api/v1/users/{user['id']}", json={"role": role["code"]}, headers=H(tok))
    # 管理员再把角色改成 self（模拟模板变更）
    matrix = role_matrix(client, tok, role["id"])
    matrix["customers.read"] = "self"
    put_matrix(client, tok, role["id"], matrix)
    # 用户打开旧页面后保存回「角色当前值」，不应写个人行
    current = me_perms(client, user_tok)
    r = client.put(f"/api/v1/users/{user['id']}/permissions", json={"permissions": current}, headers=H(tok))
    assert r.status_code == 200
    rows = db.query(SysUserPermission).filter(SysUserPermission.user_id == user["id"]).count()
    assert rows == 0, "与角色矩阵相同的值不应落成个人差异"


def test_admin_role_cannot_be_edited_disabled_or_deleted(client):
    tok = login(client)
    roles = {r["code"]: r for r in client.get("/api/v1/roles", headers=H(tok)).json()}
    aid = roles["admin"]["id"]
    assert client.put(f"/api/v1/roles/{aid}", json={"name": "超级管理员"}, headers=H(tok)).status_code == 400
    assert client.put(f"/api/v1/roles/{aid}/permissions", json={"permissions": {}}, headers=H(tok)).status_code == 400
    assert client.put(f"/api/v1/roles/{aid}", json={"is_active": False}, headers=H(tok)).status_code == 400
    # R15 之后不再提供删除端点，任何角色都只能停用
    assert client.delete(f"/api/v1/roles/{aid}", headers=H(tok)).status_code in (404, 405)


def test_role_can_be_disabled_but_has_no_delete_endpoint(client):
    tok = login(client)
    role = make_role(client, tok, name="售前D")
    user, user_tok = _mk(client, "r15_u4", "sales")
    client.patch(f"/api/v1/users/{user['id']}", json={"role": role["code"]}, headers=H(tok))

    # 无用户的角色也没有删除入口（接口层已移除）
    assert client.delete(f"/api/v1/roles/{role['id']}", headers=H(tok)).status_code in (404, 405)
    assert client.put(f"/api/v1/roles/{role['id']}", json={"is_active": False}, headers=H(tok)).status_code == 200

    # 停用后：不再出现在分配下拉；已分配用户仍可登录、权限不变
    options = client.get("/api/v1/roles/options", headers=H(tok)).json()
    assert all(o["code"] != role["code"] for o in options)
    before = me_perms(client, user_tok)
    assert client.post("/api/v1/auth/login", json={"username": "r15_u4", "password": "pass12345"}).status_code == 200
    assert me_perms(client, user_tok) == before

    # 已有角色不能再分配给新用户
    other, _ = _mk(client, "r15_u5", "sales")
    r = client.patch(f"/api/v1/users/{other['id']}", json={"role": role["code"]}, headers=H(tok))
    assert r.status_code == 400


def test_create_user_without_role_defaults_to_sales(client, db):
    tok = login(client)
    r = client.post(
        "/api/v1/users",
        json={"username": "r15_norole", "password": "pass12345", "name": "默认角色"},
        headers=H(tok),
    )
    assert r.status_code == 200, r.text
    assert r.json()["role"] == "sales"
    assert r.json()["role_name"] == "销售"
    # 不会因为 sort 最小而落到 admin
    assert db.query(SysUser).filter(SysUser.username == "r15_norole").first().role == "sales"


def test_cannot_assign_locked_role_without_admin(client):
    """防提权：非锁定角色的人即使有 users.manage，也不能把别人设成管理员。"""
    tok = login(client)
    role = make_role(client, tok, name="人事")
    matrix = role_matrix(client, tok, role["id"])
    matrix["users.manage"] = "all"
    put_matrix(client, tok, role["id"], matrix)

    hr, hr_tok = _mk(client, "r15_hr", "sales")
    client.patch(f"/api/v1/users/{hr['id']}", json={"role": role["code"]}, headers=H(tok))
    target, _ = _mk(client, "r15_t1", "sales")
    r = client.patch(f"/api/v1/users/{target['id']}", json={"role": "admin"}, headers=H(hr_tok))
    assert r.status_code == 400


def test_duplicate_role_name_rejected(client):
    tok = login(client)
    make_role(client, tok, name="重名角色")
    r = client.post("/api/v1/roles", json={"name": "重名角色"}, headers=H(tok))
    assert r.status_code == 400


def test_role_matrix_only_accepts_known_keys(client):
    tok = login(client)
    role = make_role(client, tok, name="售前E")
    out = put_matrix(client, tok, role["id"], {
        "customers.read": "team",
        "notamodule.read": "all",
        "customers.notanaction": "all",
        "customers.update": "illegal-scope",
    })
    assert out["changed_keys"] == 1
    matrix = role_matrix(client, tok, role["id"])
    assert matrix["customers.read"] == "team"
    assert "notamodule.read" not in matrix
