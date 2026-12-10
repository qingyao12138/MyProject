# -*- coding: utf-8 -*-
"""R14 团队关系：主管邀请销售 / 销售申请离队，双方确认后生效。"""

from tests.conftest import auth_header, make_user


def me(client, token):
    r = client.get("/api/v1/auth/me", headers=auth_header(token))
    assert r.status_code == 200, r.text
    return r.json()


def notes(client, token):
    r = client.get("/api/v1/notifications", headers=auth_header(token))
    assert r.status_code == 200, r.text
    return r.json()["items"]


def invite(client, mtok, sales_id, message=None):
    return client.post(
        "/api/v1/team/invites",
        json={"sales_id": sales_id, "message": message},
        headers=auth_header(mtok),
    )


def respond(client, token, rid, action):
    return client.post(
        f"/api/v1/team/requests/{rid}/respond", json={"action": action}, headers=auth_header(token)
    )


def join_team(client, mtok, sales_id, stok):
    """主管邀请 + 销售同意，返回 request id。"""
    r = invite(client, mtok, sales_id)
    assert r.status_code == 200, r.text
    rid = r.json()["id"]
    assert respond(client, stok, rid, "accept").status_code == 200
    return rid


def test_invite_accept_flow(client):
    mgr, mtok = make_user(client, "tm_m1", "manager", "主管甲")
    sales, stok = make_user(client, "tm_s1", "sales", "销售甲")
    assert me(client, stok)["manager_id"] is None

    cands = client.get("/api/v1/team/candidates", headers=auth_header(mtok)).json()["items"]
    assert any(c["id"] == sales["id"] for c in cands)

    r = invite(client, mtok, sales["id"], "欢迎加入")
    assert r.status_code == 200, r.text
    rid = r.json()["id"]

    # 销售侧：通知带 ref_id，可原地处理；团队页出现待处理
    note = next(n for n in notes(client, stok) if n["ntype"] == "team_invite")
    assert note["ref_id"] == rid and "主管甲" in note["title"]
    ov = client.get("/api/v1/team/overview", headers=auth_header(stok)).json()
    assert [x["id"] for x in ov["incoming"]] == [rid]
    assert ov["can_request_leave"] is False  # 还没入队

    assert respond(client, stok, rid, "accept").status_code == 200
    assert me(client, stok)["manager_id"] == mgr["id"]
    # 主管侧：成员列表 + 结果通知
    assert [m["id"] for m in me(client, mtok)["team_members"]] == [sales["id"]]
    assert any(n["ntype"] == "team_invite_result" for n in notes(client, mtok))
    # 重复处理：400（不是 500）
    assert respond(client, stok, rid, "accept").status_code == 400

    # 入队后销售可申请离队
    ov = client.get("/api/v1/team/overview", headers=auth_header(stok)).json()
    assert ov["manager"]["id"] == mgr["id"]
    assert ov["can_request_leave"] is True


def test_invite_decline_keeps_relationship(client):
    _, mtok = make_user(client, "tm_m2", "manager", "主管乙")
    sales, stok = make_user(client, "tm_s2", "sales", "销售乙")
    rid = invite(client, mtok, sales["id"]).json()["id"]
    assert respond(client, stok, rid, "decline").status_code == 200
    assert me(client, stok)["manager_id"] is None
    assert any(n["ntype"] == "team_invite_result" for n in notes(client, mtok))


def test_invite_guards(client):
    mgr, mtok = make_user(client, "tm_m3", "manager", "主管丙")
    sales, stok = make_user(client, "tm_s3", "sales", "销售丙")
    _, other_tok = make_user(client, "tm_s4", "sales", "销售丁")
    _, ops_tok = make_user(client, "tm_o1", "ops", "运营甲")

    # 销售/运营不能邀请
    assert invite(client, stok, sales["id"]).status_code == 403
    assert invite(client, ops_tok, sales["id"]).status_code == 403
    # 只能邀请销售账号
    r = invite(client, mtok, "999999")
    assert r.status_code == 404
    # 邀请自己（主管角色）→ 非销售账号
    assert invite(client, mtok, mgr["id"]).status_code == 400

    rid = invite(client, mtok, sales["id"]).json()["id"]
    # 重复邀请
    assert invite(client, mtok, sales["id"]).status_code == 400
    # 非被邀请人不能处理
    assert respond(client, other_tok, rid, "accept").status_code == 403
    assert respond(client, mtok, rid, "accept").status_code == 403
    # 非发起人不能撤回
    assert client.post(f"/api/v1/team/requests/{rid}/cancel", headers=auth_header(stok)).status_code == 403
    # 主管不能申请离队
    assert client.post("/api/v1/team/leave", json={}, headers=auth_header(mtok)).status_code == 403


def test_invite_can_be_cancelled(client):
    _, mtok = make_user(client, "tm_m4", "manager", "主管丁")
    sales, stok = make_user(client, "tm_s5", "sales", "销售戊")
    rid = invite(client, mtok, sales["id"]).json()["id"]
    r = client.post(f"/api/v1/team/requests/{rid}/cancel", headers=auth_header(mtok))
    assert r.status_code == 200, r.text
    assert any(n["ntype"] == "team_cancelled" for n in notes(client, stok))
    assert respond(client, stok, rid, "accept").status_code == 400
    assert me(client, stok)["manager_id"] is None


def test_leave_accept_and_decline(client):
    mgr, mtok = make_user(client, "tm_m5", "manager", "主管戊")
    sales, stok = make_user(client, "tm_s6", "sales", "销售己")
    _, other_mtok = make_user(client, "tm_m6", "manager", "主管己")
    join_team(client, mtok, sales["id"], stok)

    # 未在团队时不能申请（用另一个销售验证）
    lone, lone_tok = make_user(client, "tm_s7", "sales", "销售庚")
    assert client.post("/api/v1/team/leave", json={}, headers=auth_header(lone_tok)).status_code == 400

    r = client.post("/api/v1/team/leave", json={"message": "想换组"}, headers=auth_header(stok))
    assert r.status_code == 200, r.text
    rid = r.json()["id"]
    # 重复申请
    assert client.post("/api/v1/team/leave", json={}, headers=auth_header(stok)).status_code == 400
    # 主管收到离队通知
    note = next(n for n in notes(client, mtok) if n["ntype"] == "team_leave")
    assert note["ref_id"] == rid
    # 其它主管不能处理
    assert respond(client, other_mtok, rid, "decline").status_code == 403

    # 拒绝 → 关系保留
    assert respond(client, mtok, rid, "decline").status_code == 200
    assert me(client, stok)["manager_id"] == mgr["id"]
    assert any(n["ntype"] == "team_leave_result" for n in notes(client, stok))

    # 再申请 → 同意 → 关系解除
    rid2 = client.post("/api/v1/team/leave", json={}, headers=auth_header(stok)).json()["id"]
    assert respond(client, mtok, rid2, "accept").status_code == 200
    assert me(client, stok)["manager_id"] is None
    assert me(client, mtok)["team_members"] == []
    assert any(n["ntype"] == "team_leave_result" for n in notes(client, stok))


def test_leave_stale_after_admin_reassign(client):
    """管理员直接改主管后，旧主管处理离队申请应提示失效，不能把人从新团队踢掉。"""
    _, mtok_a = make_user(client, "tm_m7", "manager", "主管庚")
    mgr_b, mtok_b = make_user(client, "tm_m8", "manager", "主管辛")
    sales, stok = make_user(client, "tm_s8", "sales", "销售辛")
    join_team(client, mtok_a, sales["id"], stok)
    rid = client.post("/api/v1/team/leave", json={}, headers=auth_header(stok)).json()["id"]

    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    r = client.patch(
        f"/api/v1/users/{sales['id']}",
        json={"manager_id": mgr_b["id"]},
        headers=auth_header(admin["access_token"]),
    )
    assert r.status_code == 200, r.text

    assert respond(client, mtok_a, rid, "accept").status_code == 400
    assert me(client, stok)["manager_id"] == mgr_b["id"]

    # 新主管拒绝旧团队遗留的离队申请
    rid2 = client.post("/api/v1/team/leave", json={}, headers=auth_header(stok)).json()["id"]
    assert respond(client, mtok_b, rid2, "accept").status_code == 200
    assert me(client, stok)["manager_id"] is None


# ---------- R16：团队能力改为角色权限点（team.lead / team.join） ----------

def _admin_tok(client):
    return client.post(
        "/api/v1/auth/login", json={"username": "admin", "password": "admin123"}
    ).json()["access_token"]


def _make_role(client, atok, name, copy_from="sales", **overrides):
    """建角色（复制某内置角色）并按 overrides 改矩阵，返回角色 dict。"""
    r = client.post(
        "/api/v1/roles", json={"name": name, "copy_from": copy_from}, headers=auth_header(atok)
    )
    assert r.status_code == 200, r.text
    role = r.json()
    m = client.get(f"/api/v1/roles/{role['id']}/permissions", headers=auth_header(atok)).json()["permissions"]
    m.update(overrides)
    r = client.put(
        f"/api/v1/roles/{role['id']}/permissions", json={"permissions": m}, headers=auth_header(atok)
    )
    assert r.status_code == 200, r.text
    return role


def test_builtin_team_matrix(client):
    """内置模板：主管带团队不带入队，销售可入队不带团队，运营都不参与。"""
    atok = _admin_tok(client)
    ids = {r["code"]: r["id"] for r in client.get("/api/v1/roles", headers=auth_header(atok)).json()}

    def matrix(code):
        return client.get(f"/api/v1/roles/{ids[code]}/permissions", headers=auth_header(atok)).json()["permissions"]

    assert matrix("manager")["team.lead"] != "none"
    assert matrix("manager")["team.join"] == "none"
    assert matrix("sales")["team.join"] != "none"
    assert matrix("sales")["team.lead"] == "none"
    assert matrix("ops")["team.lead"] == "none" and matrix("ops")["team.join"] == "none"


def test_custom_role_with_team_lead_can_manage_team(client):
    """自定义角色勾上「带团队」即可邀请成员、看团队；收回后立即失效（不重登）。"""
    atok = _admin_tok(client)
    role = _make_role(client, atok, "团队长", copy_from="sales", **{"team.lead": "all", "team.join": "none"})
    lead, ltok = make_user(client, "tm_c1", role["code"], "团队长甲")
    member, stok = make_user(client, "tm_c2", "sales", "成员甲")

    cands = client.get("/api/v1/team/candidates", headers=auth_header(ltok))
    assert cands.status_code == 200, cands.text
    assert any(c["id"] == member["id"] for c in cands.json()["items"])

    rid = invite(client, ltok, member["id"]).json()["id"]
    assert respond(client, stok, rid, "accept").status_code == 200
    assert me(client, stok)["manager_id"] == lead["id"]

    ov = client.get("/api/v1/team/overview", headers=auth_header(ltok)).json()
    assert ov["can_lead"] is True and ov["can_join"] is False
    assert [m["id"] for m in ov["members"]] == [member["id"]]

    # 管理员收回「带团队」→ 立即 403，且团队页降级为成员视角
    m = client.get(f"/api/v1/roles/{role['id']}/permissions", headers=auth_header(atok)).json()["permissions"]
    m["team.lead"] = "none"
    client.put(f"/api/v1/roles/{role['id']}/permissions", json={"permissions": m}, headers=auth_header(atok))
    assert client.get("/api/v1/team/candidates", headers=auth_header(ltok)).status_code == 403
    assert invite(client, ltok, member["id"]).status_code == 403
    ov = client.get("/api/v1/team/overview", headers=auth_header(ltok)).json()
    assert ov["can_lead"] is False and ov["members"] == []


def test_custom_role_without_join_cannot_be_invited(client):
    """角色未开放「可入队」：不出现在候选名单、不能被邀请、不能申请离队。"""
    atok = _admin_tok(client)
    role = _make_role(client, atok, "只读岗", copy_from="sales", **{"team.join": "none"})
    _, mtok = make_user(client, "tm_c3", "manager", "主管客")
    person, ptok = make_user(client, "tm_c4", role["code"], "只读甲")

    cands = client.get("/api/v1/team/candidates", headers=auth_header(mtok)).json()["items"]
    assert all(c["id"] != person["id"] for c in cands)
    assert invite(client, mtok, person["id"]).status_code == 400
    assert client.post("/api/v1/team/leave", json={}, headers=auth_header(ptok)).status_code == 403


def test_personal_override_can_revoke_join(client):
    """个人微调把 team.join 关掉，也应从候选名单剔除且邀请失败（角色没变）。"""
    atok = _admin_tok(client)
    _, mtok = make_user(client, "tm_c5", "manager", "主管丁")
    sales, _ = make_user(client, "tm_c6", "sales", "销售客")

    perms = client.get(f"/api/v1/users/{sales['id']}/permissions", headers=auth_header(atok)).json()["permissions"]
    perms["team.join"] = "none"
    r = client.put(
        f"/api/v1/users/{sales['id']}/permissions", json={"permissions": perms}, headers=auth_header(atok)
    )
    assert r.status_code == 200, r.text

    cands = client.get("/api/v1/team/candidates", headers=auth_header(mtok)).json()["items"]
    assert all(c["id"] != sales["id"] for c in cands)
    assert invite(client, mtok, sales["id"]).status_code == 400


def test_user_list_exposes_can_lead(client):
    """用户列表带 can_lead：内置主管与自定义「带团队」角色为 True，普通销售为 False。"""
    atok = _admin_tok(client)
    role = _make_role(client, atok, "团队长二", copy_from="sales", **{"team.lead": "all", "team.join": "none"})
    make_user(client, "tm_d1", "manager", "主管列")
    make_user(client, "tm_d2", "sales", "销售列")
    make_user(client, "tm_d3", role["code"], "团队长列")

    rows = client.get("/api/v1/users", headers=auth_header(atok)).json()
    by = {r["username"]: r for r in rows}
    assert by["tm_d1"]["can_lead"] is True
    assert by["tm_d2"]["can_lead"] is False
    assert by["tm_d3"]["can_lead"] is True
    assert by["tm_d3"]["role_name"] == "团队长二"
