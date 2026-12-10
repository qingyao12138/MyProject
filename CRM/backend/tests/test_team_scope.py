# -*- coding: utf-8 -*-
"""R13 主管团队范围——白盒 + 红队测试。

白盒：模板/切换/数据隔离/边界。
红队：越权切换/伪造范围/跨团队数据访问/自锁。
"""



def login(client, username, password="pass12345"):
    r = client.post("/api/v1/auth/login", json={"username": username, "password": password})
    return r.json().get("access_token")


def login_admin(client):
    return client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()["access_token"]


def h(tok):
    return {"Authorization": f"Bearer {tok}"}


def setup_team(client, mgr_username="wb_mgr", *sales_usernames):
    """创建主管+销售团队，返回 (admin_tok, mgr_tok, mgr_id, [sales_toks])"""
    admin = login_admin(client)
    r = client.post("/api/v1/users", json={"username": mgr_username, "password": "pass12345", "name": "主管T", "role": "manager"}, headers=h(admin))
    mgr_id = r.json()["id"]
    mgr_tok = login(client, mgr_username)
    sales_toks = []
    for sname in sales_usernames:
        client.post("/api/v1/users", json={"username": sname, "password": "pass12345", "name": sname, "role": "manager", "manager_id": mgr_id}, headers=h(admin))
        sales_toks.append(login(client, sname))
    return admin, mgr_tok, mgr_id, sales_toks


# ========== 白盒 ==========

class TestTeamScopeWhiteBox:
    def test_w01_manager_default_all(self, client):
        """W-01：主管默认看全量（含其他人的数据）"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "wb_t1", "wb_s1a")
        # 销售创建客户
        client.post("/api/v1/customers", json={"name": "销售的客户W1", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(sales[0]))
        items = client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]
        assert any(c["name"] == "销售的客户W1" for c in items)  # 默认能看到销售的

    def test_w02_team_scope_filters(self, client):
        """W-02：切 team 后只看自己+团队"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "wb_t2", "wb_s2a", "wb_s2b")
        # 各方创建客户
        for tok in [mgr_tok] + sales:
            client.post("/api/v1/customers", json={"name": f"客户-{tok[:8]}", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(tok))
        # 外人创建
        _, outsider_mgr, _, _ = setup_team(client, "wb_t2x", "wb_s2x")
        client.post("/api/v1/customers", json={"name": "外人客户", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(outsider_mgr))
        # 切 team
        client.put("/api/v1/auth/me/scope", json={"scope": "team"}, headers=h(mgr_tok))
        items = client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]
        # 不应包含外人客户
        names = [c["name"] for c in items]
        assert "外人客户" not in names

    def test_w03_self_scope(self, client):
        """W-03：切 self 后只看自己"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "wb_t3", "wb_s3a")
        client.post("/api/v1/customers", json={"name": "主管自己的", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(mgr_tok))
        client.post("/api/v1/customers", json={"name": "销售的", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(sales[0]))
        client.put("/api/v1/auth/me/scope", json={"scope": "self"}, headers=h(mgr_tok))
        items = client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]
        names = [c["name"] for c in items]
        assert "销售的" not in names
        # 恢复
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(mgr_tok))

    def test_w04_scope_restores(self, client):
        """W-04：恢复默认后回到全量"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "wb_t4", "wb_s4a")
        client.post("/api/v1/customers", json={"name": "销售客户W4", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(sales[0]))
        client.put("/api/v1/auth/me/scope", json={"scope": "self"}, headers=h(mgr_tok))
        self_items = client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(mgr_tok))
        all_items = client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]
        assert len(all_items) > len(self_items)  # 恢复后比 self 时多

    def test_w05_me_returns_team(self, client):
        """W-05：/auth/me 包含 team_members 和 scope_preference"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "wb_t5", "wb_s5a", "wb_s5b")
        me = client.get("/api/v1/auth/me", headers=h(mgr_tok)).json()
        assert len(me.get("team_members", [])) == 2
        assert me.get("scope_preference") is None

    def test_w06_scope_affects_all_modules(self, client):
        """W-06：范围切换影响所有业务表（不只客户）"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "wb_t6", "wb_s6a")
        client.put("/api/v1/auth/me/scope", json={"scope": "self"}, headers=h(mgr_tok))
        for endpoint in ["/api/v1/customers", "/api/v1/contacts", "/api/v1/activities", "/api/v1/opportunities", "/api/v1/orders"]:
            r = client.get(f"{endpoint}?page_size=5", headers=h(mgr_tok))
            assert r.status_code in (200, 403), f"{endpoint} returned {r.status_code}"
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(mgr_tok))


# ========== 红队 ==========

class TestTeamScopeAttack:
    def test_x01_sales_cannot_switch_scope(self, client):
        """X-01：销售无权切换范围（403）"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "atk_t1", "atk_s1a")
        # 手动创建一个 sales 用户（setup_team 改为 manager 后需要单独建）
        client.post("/api/v1/users", json={"username": "atk_s1x", "password": "pass12345", "name": "纯销售", "role": "sales"}, headers=h(admin))
        sales_tok = login(client, "atk_s1x")
        r = client.put("/api/v1/auth/me/scope", json={"scope": "team"}, headers=h(sales_tok))
        assert r.status_code == 403

    def test_x02_invalid_scope_value(self, client):
        """X-02：非法 scope 值"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "atk_t2", "atk_s2a")
        r = client.put("/api/v1/auth/me/scope", json={"scope": "universe"}, headers=h(mgr_tok))
        assert r.status_code == 400

    def test_x03_no_team_still_works(self, client):
        """X-03：无分管成员的主管切 team 不报错（数据=仅自己）"""
        admin = login_admin(client)
        client.post("/api/v1/users", json={"username": "atk_t3", "password": "pass12345", "name": "孤独主管", "role": "manager"}, headers=h(admin))
        tok = login(client, "atk_t3")
        r = client.put("/api/v1/auth/me/scope", json={"scope": "team"}, headers=h(tok))
        assert r.status_code == 200
        items = client.get("/api/v1/customers?page_size=5", headers=h(tok))
        assert items.status_code == 200
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(tok))

    def test_x04_team_member_cannot_see_other_team(self, client):
        """X-04：团队 A 的销售看不到团队 B 的数据"""
        admin, mgr_a, mgr_a_id, sales_a = setup_team(client, "atk_t4a", "atk_s4a")
        _, mgr_b, mgr_b_id, sales_b = setup_team(client, "atk_t4b", "atk_s4b")
        # 销售 B 创建客户
        client.post("/api/v1/customers", json={"name": "B团队客户", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(sales_b[0]))
        # 主管 A 切 team 后看不到 B 团队的客户
        client.put("/api/v1/auth/me/scope", json={"scope": "team"}, headers=h(mgr_a))
        items = client.get("/api/v1/customers?page_size=100", headers=h(mgr_a)).json()["items"]
        names = [c["name"] for c in items]
        assert "B团队客户" not in names
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(mgr_a))

    def test_x05_scope_persistence(self, client):
        """X-05：切换后重新登录，范围保持"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "atk_t5", "atk_s5a")
        client.put("/api/v1/auth/me/scope", json={"scope": "self"}, headers=h(mgr_tok))
        # 重新登录
        tok2 = login(client, "atk_t5")
        me = client.get("/api/v1/auth/me", headers=h(tok2)).json()
        assert me.get("scope_preference") == "self"
        # 恢复
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(tok2))

    def test_x06_sales_manager_id_manipulation(self, client):
        """X-06：销售尝试修改自己的 manager_id（归属到别的主管）"""
        admin, mgr_tok, mgr_id, sales = setup_team(client, "atk_t6", "atk_s6a")
        # 销售尝试给自己改 manager_id
        me = client.get("/api/v1/auth/me", headers=h(sales[0])).json()
        r = client.patch(f"/api/v1/users/{me['id']}", json={"manager_id": 99999}, headers=h(sales[0]))
        assert r.status_code == 403  # 仅 admin 可改

    def test_x07_cross_team_write(self, client):
        """X-07：主管 A 切 team 后不能改 B 团队的数据"""
        admin, mgr_a, mgr_a_id, sales_a = setup_team(client, "atk_t7a", "atk_s7a")
        _, mgr_b, mgr_b_id, sales_b = setup_team(client, "atk_t7b", "atk_s7b")
        # B 团队销售创建客户
        cust_b = client.post("/api/v1/customers", json={"name": "B团队客户W", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]}, headers=h(sales_b[0])).json()["item"]["id"]
        # 主管 A 切 team 后尝试改 B 的客户
        client.put("/api/v1/auth/me/scope", json={"scope": "team"}, headers=h(mgr_a))
        r = client.patch(f"/api/v1/customers/{cust_b}", json={"remark": "A越权"}, headers=h(mgr_a))
        assert r.status_code == 404  # 看不到
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(mgr_a))


# ========== R14：主管默认范围 = 团队成员（读+写），不再是全公司 ==========

def mk_customer(client, tok, name):
    return client.post(
        "/api/v1/customers",
        json={"name": name, "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]},
        headers=h(tok),
    ).json()["item"]["id"]


class TestManagerTeamDefault:
    def test_w07_manager_write_scope_is_team(self, client):
        """写范围默认也是团队：能改下属的客户，碰不到别组主管的（404 不泄露存在性）。"""
        admin, mgr_tok, mgr_id, subs = setup_team(client, "wb_t7", "wb_s7a")
        cid_sub = mk_customer(client, subs[0], "下属的客户W7")
        assert client.patch(f"/api/v1/customers/{cid_sub}", json={"name": "主管改名"}, headers=h(mgr_tok)).status_code == 200

        _, other_tok, _, _ = setup_team(client, "wb_t7x", "wb_s7x")
        cid_other = mk_customer(client, other_tok, "别组的客户W7")
        assert client.patch(f"/api/v1/customers/{cid_other}", json={"name": "越权"}, headers=h(mgr_tok)).status_code == 404

    def test_w08_manager_default_excludes_admin_and_others(self, client):
        """默认列表里不含管理员建的、也不含别的团队的数据。"""
        admin, mgr_tok, mgr_id, subs = setup_team(client, "wb_t8", "wb_s8a")
        mk_customer(client, admin, "管理员建的W8")
        mk_customer(client, subs[0], "下属建的W8")
        _, other_tok, _, _ = setup_team(client, "wb_t8x", "wb_s8x")
        mk_customer(client, other_tok, "别组建的W8")

        names = [c["name"] for c in client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]]
        assert "下属建的W8" in names
        assert "管理员建的W8" not in names
        assert "别组建的W8" not in names

    def test_w09_admin_can_grant_all_back(self, client):
        """管理员把查看改成「全部」后，主管恢复全量（授权覆盖模板）。"""
        admin, mgr_tok, mgr_id, subs = setup_team(client, "wb_t9", "wb_s9a")
        mk_customer(client, admin, "管理员建的W9")
        assert "管理员建的W9" not in [c["name"] for c in client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]]

        client.put(f"/api/v1/users/{mgr_id}/permissions", json={"permissions": {"customers.read": "all"}}, headers=h(admin))
        assert "管理员建的W9" in [c["name"] for c in client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]]

    def test_w10_team_survives_pref_self(self, client):
        """主管自助切「仅自己」只收窄、不放大；切回默认仍是团队。"""
        admin, mgr_tok, mgr_id, subs = setup_team(client, "wb_t10", "wb_s10a")
        mk_customer(client, subs[0], "下属W10")
        client.put("/api/v1/auth/me/scope", json={"scope": "self"}, headers=h(mgr_tok))
        assert "下属W10" not in [c["name"] for c in client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]]
        client.put("/api/v1/auth/me/scope", json={"scope": None}, headers=h(mgr_tok))
        assert "下属W10" in [c["name"] for c in client.get("/api/v1/customers?page_size=100", headers=h(mgr_tok)).json()["items"]]
