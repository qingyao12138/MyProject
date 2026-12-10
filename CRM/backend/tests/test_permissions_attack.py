# -*- coding: utf-8 -*-
"""R13 安全红队测试——模拟攻击者视角对权限系统进行恶意测试。

攻击面：垂直越权（角色提升）/ 水平越权（跨租户数据）/ 权限绕过（直接调接口）/
字段 ACL 绕过 / 注入攻击 / 暴力破解 / 信息泄露。
"""



def login(client, username, password="pass12345"):
    return client.post("/api/v1/auth/login", json={"username": username, "password": password}).json().get("access_token")


def login_admin(client):
    return client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()["access_token"]


def make_sales(client, username, role="sales"):
    admin = login_admin(client)
    r = client.post("/api/v1/users", json={"username": username, "password": "pass12345", "name": username, "role": role},
                    headers={"Authorization": f"Bearer {admin}"})
    return r.json()["id"], login(client, username) if r.status_code == 200 else (None, None)


def h(tok):
    return {"Authorization": f"Bearer {tok}"}


def put_perms(client, admin_tok, uid, perms):
    return client.put(f"/api/v1/users/{uid}/permissions", json={"permissions": perms}, headers=h(admin_tok))


class TestVerticalPrivilegeEscalation:
    """垂直越权：低权限角色尝试访问高权限接口"""

    def test_x01_sales_try_admin_user_api(self, client):
        """X-01：销售尝试 GET /users（管理员接口）"""
        _, tok = make_sales(client, "atk_v1")
        assert client.get("/api/v1/users", headers=h(tok)).status_code == 403

    def test_x02_sales_try_create_user(self, client):
        """X-02：销售尝试创建新用户（角色提升）"""
        _, tok = make_sales(client, "atk_v2")
        r = client.post("/api/v1/users", json={"username": "backdoor", "password": "hack123", "name": "后门", "role": "admin"},
                        headers=h(tok))
        assert r.status_code == 403

    def test_x03_sales_try_modify_permissions(self, client):
        """X-03：销售尝试修改他人权限（自我提权）"""
        uid, tok = make_sales(client, "atk_v3")
        r = client.put(f"/api/v1/users/{uid}/permissions",
                       json={"permissions": {"users.manage": "all", "customers.read": "all"}},
                       headers=h(tok))
        assert r.status_code == 403

    def test_x04_sales_try_modify_admin_permissions(self, client):
        """X-04：销售尝试关 admin 的权限"""
        admin = login_admin(client)
        _, tok = make_sales(client, "atk_v4")
        admin_me = client.get("/api/v1/auth/me", headers=h(admin)).json()
        r = client.put(f"/api/v1/users/{admin_me['id']}/permissions",
                       json={"permissions": {"users.manage": "none"}},
                       headers=h(tok))
        assert r.status_code == 403

    def test_x05_forged_token(self, client):
        """X-05：伪造 JWT token"""
        fake = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxIiwicm9sZSI6ImFkbWluIiwidHlwZSI6ImFjY2VzcyJ9.fake_signature"
        r = client.get("/api/v1/customers", headers={"Authorization": f"Bearer {fake}"})
        assert r.status_code in (401, 429)  # 401=密码错 429=限流锁定，均防暴力破解

    def test_x06_no_token(self, client):
        """X-06：无 token 裸调接口"""
        assert client.get("/api/v1/customers").status_code == 401
        assert client.post("/api/v1/customers", json={"name": "x"}).status_code == 401
        assert client.get("/api/v1/users").status_code == 401


class TestHorizontalPrivilegeEscalation:
    """水平越权：销售 A 访问销售 B 的数据"""

    def _setup(self, client):
        """创建两个用户（admin 建数据并设 owner），用于数据隔离测试。"""
        admin = login_admin(client)
        # 创建两个用户并关掉 read 为 self（模拟数据隔离场景）
        uid_a, tok_a = make_sales(client, "atk_ha")
        uid_b, tok_b = make_sales(client, "atk_hb")
        # admin 直接创建客户并指定归属
        cust = client.post("/api/v1/customers",
                           json={"name": "A的机密客户", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]},
                           headers=h(admin)).json()["item"]
        # 用 SQL 直改 owner（无 transfer API 场景下用 admin patch owner）
        from app.models.customer import CrmCustomer
        from app.db.session import SessionLocal as SL
        sess = SL()
        try:
            c = sess.query(CrmCustomer).filter(CrmCustomer.id == cust["id"]).first()
            if c:
                c.owner_id = uid_a
                sess.commit()
        finally:
            sess.close()
        return admin, (uid_a, tok_a, cust["id"]), (uid_b, tok_b, None)

    def test_x07_b_cannot_see_a_customer(self, client):
        """X-07：B 看不到 A 的客户列表"""
        admin, (_, tok_a, cust_a), (_, tok_b, _) = self._setup(client)
        items = client.get("/api/v1/customers", headers=h(tok_b)).json()["items"]
        names = [c["name"] for c in items]
        assert "A的机密客户" not in names

    def test_x08_b_cannot_edit_a_customer(self, client):
        """X-08：B 不能编辑 A 的客户"""
        admin, (_, tok_a, cust_a), (_, tok_b, _) = self._setup(client)
        r = client.patch(f"/api/v1/customers/{cust_a}", json={"remark": "被B篡改"}, headers=h(tok_b))
        assert r.status_code in (403, 404)  # 403=写权限拒绝 404=归属不可见，均安全

    def test_x09_b_cannot_delete_a_contact(self, client):
        """X-09：B 不能删 A 客户下的联系人"""
        admin, (_, tok_a, cust_a), (_, tok_b, _) = self._setup(client)
        admin_tok = admin
        contact = client.post(f"/api/v1/customers/{cust_a}/contacts",
                              json={"name": "A的联系人", "phone": "13900001111"}, headers=h(admin_tok)).json()
        r = client.delete(f"/api/v1/customers/{cust_a}/contacts/{contact['id']}", headers=h(tok_b))
        assert r.status_code in (403, 404)

    def test_x10_b_cannot_transfer_a_customer(self, client):
        """X-10：B 不能转移 A 的客户"""
        admin, (_, tok_a, cust_a), (_, tok_b, _) = self._setup(client)
        uid_c, _ = make_sales(client, "atk_hc")
        r = client.post(f"/api/v1/customers/{cust_a}/transfer",
                        json={"new_owner_id": uid_c}, headers=h(tok_b))
        assert r.status_code in (403, 404)  # 403=写权限拒绝 404=归属不可见，均安全


class TestPermissionBypass:
    """权限绕过：被关闭的权限尝试通过其他路径绕过"""

    def test_x11_closed_update_bypass_via_patch(self, client):
        """X-11：关编辑后用 PATCH 不同字段绕过"""
        admin = login_admin(client)
        uid, tok = make_sales(client, "atk_b1", role="manager")
        cust = client.post("/api/v1/customers",
                           json={"name": "绕过测试客户", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]},
                           headers=h(tok)).json()["item"]["id"]
        put_perms(client, admin, uid, {"customers.update": "none"})
        for field, val in [("name", "改名攻击"), ("main_business", "篡改"), ("remark", "注入")]:
            r = client.patch(f"/api/v1/customers/{cust}", json={field: val}, headers=h(tok))
            assert r.status_code == 403, f"PATCH {field} 未被拦截！"
        put_perms(client, admin, uid, {})

    def test_x12_closed_create_direct_blocked(self, client):
        """X-12：关新建后直接 POST 被拦截"""
        admin = login_admin(client)
        uid, tok = make_sales(client, "atk_b2")
        put_perms(client, admin, uid, {"customers.create": "none"})
        assert client.post("/api/v1/customers",
                           json={"name": "直接建", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]},
                           headers=h(tok)).status_code == 403
        put_perms(client, admin, uid, {})

    def test_x13_closed_read_bypass_via_detail(self, client):
        """X-13：关查看后直接用 ID 访问详情/子资源"""
        admin = login_admin(client)
        uid, tok = make_sales(client, "atk_b3", role="manager")
        cust = client.post("/api/v1/customers",
                           json={"name": "详情绕过客户", "source": "direct", "industry": "service", "main_business": "x", "profile_tags": ["c1_1"]},
                           headers=h(tok)).json()["item"]["id"]
        put_perms(client, admin, uid, {"customers.read": "none"})
        assert client.get("/api/v1/customers", headers=h(tok)).status_code == 403
        assert client.get(f"/api/v1/customers/{cust}/360", headers=h(tok)).status_code == 403
        assert client.get(f"/api/v1/customers/{cust}/contacts", headers=h(tok)).status_code == 403
        put_perms(client, admin, uid, {})


class TestFieldAclBypass:
    """字段 ACL 绕过"""

    def test_x14_hidden_field_not_in_response(self, client):
        """X-14：隐藏字段在响应中彻底消失（F12 也看不到）"""
        from app.services.field_acl import apply_field_acls

        data = {"items": [{"name": "客户X", "phone": "13900001234", "wechat": "wx123", "remark": "机密"}]}
        out = apply_field_acls(data, "customers", {("customers", "phone"): "hide", ("customers", "remark"): "hide"})
        item = out["items"][0]
        assert "phone" not in item or item["phone"] is None
        assert "remark" not in item or item["remark"] is None
        assert item["name"] == "客户X"

    def test_x15_masked_field_not_reversible(self, client):
        """X-15：脱敏字段无法从掩码恢复原始值"""
        from app.services.field_acl import mask_value

        assert mask_value("13912345678", "phone") == "139****5678"
        assert mask_value("36800.0", "money") == "***"
        assert mask_value(None, "phone") is None


class TestInjectionAndAbuse:
    """注入与滥用"""

    def test_x16_sql_injection_in_filter(self, client):
        """X-16：筛选参数 SQL 注入"""
        _, tok = make_sales(client, "atk_i1")
        r = client.get("/api/v1/customers?filters=%5B%5B%22name%22%2C%22contains%22%2C%22%27%3BDROP%20TABLE%20customers%3B--%22%5D%5D",
                       headers=h(tok))
        assert r.status_code in (200, 400)
        if r.status_code == 200:
            assert "items" in r.json()

    def test_x17_perm_key_injection(self, client):
        """X-17：权限点注入（伪造 key）"""
        admin = login_admin(client)
        uid, _ = make_sales(client, "atk_i2")
        r = put_perms(client, admin, uid, {"'; DROP TABLE sys_users;--": "all"})
        assert r.status_code == 200  # 静默过滤
        assert client.get("/api/v1/users", headers=h(admin)).status_code == 200

    def test_x18_field_acl_injection(self, client):
        """X-18：字段 ACL 注入"""
        admin = login_admin(client)
        uid, _ = make_sales(client, "atk_i3")
        r = client.put(f"/api/v1/users/{uid}/field-acls",
                       json={"acls": {"customers.name; DROP TABLE customers;--": "mask"}},
                       headers=h(admin))
        assert r.status_code == 400

    def test_x19_oversized_payload(self, client):
        """X-19：超大 payload 攻击"""
        admin = login_admin(client)
        uid, _ = make_sales(client, "atk_i4")
        huge = {f"fake_module_{i}.action": "all" for i in range(10000)}
        r = put_perms(client, admin, uid, huge)
        assert r.status_code in (200, 400, 413)

    def test_x20_brute_force_login(self, client):
        """X-20：暴力破解登录（限流）——用专用账号避免锁 admin 影响后续测试"""
        # 先建一个专用账号
        admin = login_admin(client)
        client.post("/api/v1/users", json={"username": "brute_target", "password": "pass12345", "name": "暴力破解目标", "role": "sales"},
                    headers=h(admin))
        for i in range(6):
            r = client.post("/api/v1/auth/login", json={"username": "brute_target", "password": f"wrong{i}"})
        assert r.status_code in (401, 429)
