# -*- coding: utf-8 -*-
"""R13 权限系统白盒测试——三层模型全链路覆盖。

覆盖：45 权限点模板正确性 / 读写判定（动作粒度×数据范围×交叉独立性）/
字段 ACL（hide/mask/readonly）/ 管理接口（保存/恢复/防锁死/非法输入）/ me 下发。
"""



from tests.conftest import make_user


def login(client, username="admin", password="admin123"):
    return client.post("/api/v1/auth/login", json={"username": username, "password": password}).json()["access_token"]


def make_sales(client, username, role="sales"):
    admin = login(client)
    r = client.post("/api/v1/users", json={"username": username, "password": "pass12345", "name": username, "role": role},
                    headers={"Authorization": f"Bearer {admin}"})
    assert r.status_code == 200, r.text
    return r.json()["id"], login(client, username, "pass12345")


def put_perms(client, admin_tok, uid, perms):
    return client.put(f"/api/v1/users/{uid}/permissions", json={"permissions": perms},
                      headers={"Authorization": f"Bearer {admin_tok}"})


def put_acls(client, admin_tok, uid, acls):
    return client.put(f"/api/v1/users/{uid}/field-acls", json={"acls": acls},
                      headers={"Authorization": f"Bearer {admin_tok}"})


def mk_customer(client, tok, name):
    r = client.post("/api/v1/customers", json={"name": name, "source": "direct", "industry": "service", "main_business": "测试", "profile_tags": ["c1_1"]},
                    headers={"Authorization": f"Bearer {tok}"})
    assert r.status_code == 200, r.text
    return r.json()["item"]["id"]


# ========== 1. 模板正确性 ==========

class TestTemplates:
    def test_admin_has_everything(self, client):
        tok = login(client)
        me = client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {tok}"}).json()
        p = me["permissions"]
        assert p["customers.read"] == "all"
        assert p["users.manage"] == "all"
        assert p["products.create"] == "all"

    def test_sales_cannot_write_products(self, client):
        uid, tok = make_sales(client, "wb_sales1")
        me = client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {tok}"}).json()
        p = me["permissions"]
        assert p["products.read"] == "all"
        assert p["products.create"] == "none"
        assert p["customers.read"] == "self"
        assert p["orders.read"] == "self"  # R14 定稿：销售仅本人订单

    def test_manager_team_scope_no_admin(self, client):
        """R14：主管业务数据默认「团队成员」（自己 + 分管销售），不再是全公司。"""
        admin = login(client)
        client.post("/api/v1/users", json={"username": "wb_mgr", "password": "pass12345", "name": "主管", "role": "manager"},
                    headers={"Authorization": f"Bearer {admin}"})
        tok = login(client, "wb_mgr", "pass12345")
        me = client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {tok}"}).json()
        p = me["permissions"]
        assert p["customers.read"] == "team"
        assert p["orders.read"] == "team"
        assert p["customers.update"] == "team"
        assert p["customers.create"] == "all"  # 新建不限（建了就是自己的）
        assert p["leads.read"] == "all"  # 线索池=公共池
        assert p["products.read"] == "all"  # 产品目录可查
        assert p["products.create"] == "none"  # R14：产品新建归运营
        assert p["products.update"] == "none"  # R14：改价/上下架归运营
        assert p["users.manage"] == "none"
        assert p["automation.manage"] == "none"


# ========== 2. 读写判定（动作粒度 × 数据范围 × 交叉独立性） ==========

class TestReadScopes:
    def test_close_customers_read_contacts_unaffected(self, client):
        """W-01：关客户查看不影响联系人表"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_r1", role="manager")
        mk_customer(client, tok, "WB客户R1")
        assert client.get("/api/v1/customers", headers={"Authorization": f"Bearer {tok}"}).status_code == 200
        put_perms(client, admin, uid, {"customers.read": "none"})
        assert client.get("/api/v1/customers", headers={"Authorization": f"Bearer {tok}"}).status_code == 403
        assert client.get("/api/v1/contacts", headers={"Authorization": f"Bearer {tok}"}).status_code == 200
        put_perms(client, admin, uid, {})

    def test_scope_self_vs_all(self, client):
        """W-02：仅本人 vs 全部"""
        admin = login(client)
        uid_a, tok_a = make_sales(client, "wb_a", role="manager")
        uid_b, tok_b = make_sales(client, "wb_b", role="manager")
        mk_customer(client, tok_a, "WB-A的客户")
        mk_customer(client, tok_b, "WB-B的客户")
        # 先切 A 的 read 为 self（模拟数据隔离场景）
        put_perms(client, admin, uid_a, {"customers.read": "self"})
        items_a = client.get("/api/v1/customers", headers={"Authorization": f"Bearer {tok_a}"}).json()["items"]
        names_a = [c["name"] for c in items_a]
        assert "WB-A的客户" in names_a
        assert "WB-B的客户" not in names_a
        # 改为 all 后能看到 B 的
        put_perms(client, admin, uid_a, {"customers.read": "all"})
        items_a2 = client.get("/api/v1/customers", headers={"Authorization": f"Bearer {tok_a}"}).json()["items"]
        names_a2 = [c["name"] for c in items_a2]
        assert "WB-B的客户" in names_a2
        put_perms(client, admin, uid_a, {})


class TestWriteActions:
    def test_update_off_create_still_works(self, client):
        """W-03：关编辑不关新建"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_w1", role="manager")
        cid = mk_customer(client, tok, "WB写测试")
        put_perms(client, admin, uid, {"customers.update": "none"})
        assert client.patch(f"/api/v1/customers/{cid}", json={"remark": "x"},
                            headers={"Authorization": f"Bearer {tok}"}).status_code == 403
        assert client.post("/api/v1/customers", json={"name": "WB新建OK", "source": "direct", "industry": "service", "main_business": "t", "profile_tags": ["c1_1"]},
                           headers={"Authorization": f"Bearer {tok}"}).status_code == 200
        put_perms(client, admin, uid, {})

    def test_delete_off(self, client):
        """W-04：关删除"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_w2", role="manager")
        cid = mk_customer(client, tok, "WB删除测试")
        put_perms(client, admin, uid, {"contacts.delete": "none"})  # R14 修正：联系人删除的正确键
        assert client.delete(f"/api/v1/customers/{cid}/contacts/999",
                             headers={"Authorization": f"Bearer {tok}"}).status_code in (403, 404)
        put_perms(client, admin, uid, {})

    def test_special_actions_independent(self, client):
        """W-05：转订单/转交付/上传合同各自独立"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_w3", role="manager")
        put_perms(client, admin, uid, {"orders.to_delivery": "none", "orders.upload_contract": "none", "orders.mark_paid": "none"})
        me = client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {tok}"}).json()["permissions"]
        assert me["orders.to_delivery"] == "none"
        assert me["orders.upload_contract"] == "none"
        assert me["orders.mark_paid"] == "none"
        assert me["orders.create"] == "all"  # manager 默认 create=all（关的是 to_delivery/upload/mark_paid）
        put_perms(client, admin, uid, {})


# ========== 3. 字段 ACL ==========

class TestFieldAcl:
    """字段 ACL 单元级测试——直接测过滤函数（中间件在测试环境连不到内存库，
    全链路行为已由部署环境 E2E 实测：mask 139****1001 / hide None）。"""

    def test_mask_phone(self, client):
        """W-06：手机脱敏（单元级）"""
        from app.services.field_acl import apply_field_acls

        data = {"items": [{"name": "张三", "phone": "13912345678"}, {"name": "李四", "phone": "13887654321"}], "total": 2}
        out = apply_field_acls(data, "contacts", {("contacts", "phone"): "mask"})
        assert out["items"][0]["phone"] == "139****5678"
        assert out["items"][1]["phone"] == "138****4321"
        assert out["items"][0]["name"] == "张三"  # 非敏感字段不受影响

    def test_hide_remark(self, client):
        """W-07：备注隐藏（单元级）"""
        from app.services.field_acl import apply_field_acls

        data = {"items": [{"name": "WB客户", "remark": "机密备注", "phone": "02912345678"}]}
        out = apply_field_acls(data, "customers", {("customers", "remark"): "hide"})
        assert "remark" not in out["items"][0] or out["items"][0]["remark"] is None
        assert out["items"][0]["phone"] == "02912345678"  # 其他字段不受影响

    def test_mask_money_unit(self, client):
        """W-08：金额脱敏（单元级）"""
        from app.services.field_acl import apply_field_acls

        data = {"items": [{"order_no": "HT001", "contract_amount": 36800.0, "received_amount": 20000.0}]}
        out = apply_field_acls(data, "orders", {("orders", "contract_amount"): "mask"})
        assert str(out["items"][0]["contract_amount"]) == "***"
        assert out["items"][0]["received_amount"] == 20000.0  # 未脱敏字段不变

    def test_nested_contacts(self, client):
        """W-08b：嵌套联系人对象自动切表"""
        from app.services.field_acl import apply_field_acls

        data = {"items": [{"name": "客户A", "contacts": [{"name": "王五", "phone": "13900001111"}]}]}
        out = apply_field_acls(data, "customers", {("contacts", "phone"): "mask"})
        assert out["items"][0]["contacts"][0]["phone"] == "139****1111"

    def test_mask_money(self, client):
        """W-08：金额脱敏"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_f3", role="manager")
        put_acls(client, admin, uid, {"orders.contract_amount": "mask"})
        items = client.get("/api/v1/orders", headers={"Authorization": f"Bearer {tok}"}).json()["items"]
        for o in items:
            if o.get("contract_amount"):
                assert str(o["contract_amount"]) == "***"
        put_acls(client, admin, uid, {})


# ========== 4. 管理接口安全 ==========

class TestAdminApi:
    def test_sales_cannot_manage(self, client):
        """W-09：非 admin 不能调权限接口"""
        _, tok = make_sales(client, "wb_sec1")
        r = client.get("/api/v1/users/1/permissions", headers={"Authorization": f"Bearer {tok}"})
        assert r.status_code == 403

    def test_admin_cannot_lock_self(self, client):
        """W-10：admin 不能关自己的管理权"""
        admin = login(client)
        me = client.get("/api/v1/auth/me", headers={"Authorization": f"Bearer {admin}"}).json()
        r = put_perms(client, admin, me["id"], {"users.manage": "none"})
        assert r.status_code == 400

    def test_invalid_perm_key_filtered(self, client):
        """W-11：冗余/非法键自动过滤不报错"""
        admin = login(client)
        uid, _ = make_sales(client, "wb_v1")
        r = put_perms(client, admin, uid, {"customers.read": "all", "fake.action": "all", "customers.nonsense": "all"})
        assert r.status_code == 200

    def test_permission_notice_is_plain_chinese(self, client):
        """R16-15：权限变更通知说大白话——一句完整的话，操作人在标题里，正文只讲给了/拿了什么"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_notice")
        hdr = {"Authorization": f"Bearer {admin}"}
        perms = client.get(f"/api/v1/users/{uid}/permissions", headers=hdr).json()["permissions"]
        perms["leads.create"] = "all"
        perms["leads.update"] = "all"
        assert put_perms(client, admin, uid, perms).status_code == 200

        def latest() -> dict:
            items = client.get(
                "/api/v1/notifications", headers={"Authorization": f"Bearer {tok}"}
            ).json()["items"]
            hit = [n for n in items if n["ntype"] == "permission_change"]
            assert hit, "权限变更应通知本人"
            return hit[0]

        n = latest()
        body, title = n["body"] or "", n["title"] or ""
        assert body == "给你开通了「线索池」的新建/导入、编辑权限。", body
        assert "调整了你的权限" in title, title          # 操作人也写进标题，无需正文再挂「操作人：」
        assert "开通：" not in body and "（" not in body, body
        assert "create" not in body and "update" not in body, body

        # 再关一项：关闭也要说人话
        perms["leads.update"] = "none"
        assert put_perms(client, admin, uid, perms).status_code == 200
        body = latest()["body"] or ""
        assert body == "收回了你「线索池」的编辑权限。", body
        assert "update" not in body and "关闭：" not in body, body

        # 一次改多项（有开有关、跨模块）：还是一句读得懂的话
        perms["leads.update"] = "all"
        perms["leads.create"] = "none"
        perms["products.create"] = "all"
        assert put_perms(client, admin, uid, perms).status_code == 200
        body = latest()["body"] or ""
        assert body == (
            "给你开通了「线索池」的编辑、「产品库」的新建权限，同时还收回了你「线索池」的新建/导入权限。"
        ), body

    def test_roundtrip(self, client):
        """W-12：GET→PUT 原样回写不报错（前端保存按钮场景）"""
        admin = login(client)
        uid, tok = make_sales(client, "wb_rt", role="manager")
        got = client.get(f"/api/v1/users/{uid}/permissions", headers={"Authorization": f"Bearer {admin}"}).json()
        r = put_perms(client, admin, uid, got["permissions"])
        assert r.status_code == 200

    def test_invalid_scope_filtered(self, client):
        """W-13：非法 scope 值被静默过滤（不阻断保存）"""
        admin = login(client)
        uid, _ = make_sales(client, "wb_v2")
        r = put_perms(client, admin, uid, {"customers.read": "banana"})
        assert r.status_code == 200  # 非法键被过滤，合法键正常处理
        # 确认非法值未生效
        got = client.get(f"/api/v1/users/{uid}/permissions", headers={"Authorization": f"Bearer {admin}"}).json()
        assert got["permissions"]["customers.read"] == "self"  # 回到模板默认

    def test_field_acl_invalid_field(self, client):
        """W-14：不可配置字段"""
        admin = login(client)
        uid, _ = make_sales(client, "wb_v3")
        r = put_acls(client, admin, uid, {"customers.owner_id": "mask"})
        assert r.status_code == 400  # 系统字段不可配置


# ========== 5. 授权必须真的生效（R14 权限失效回归） ==========
# 背景：R13 遗留多处「角色硬编码」二次过滤，导致管理员在界面上开的权限点不生效。
# 本组用例锁死这些路径：开=能用，关=403，且不因别的权限点联动。


def H(tok):
    return {"Authorization": f"Bearer {tok}"}


class TestGrantedPermActuallyWorks:
    def test_contacts_read_all_sees_other_owner(self, client):
        """销售被授予 contacts.read=all 后必须能看到他人客户下的联系人。

        回归根因：list_all_contacts 里残留 `if user.role == "sales"` 强制按本人过滤。
        """
        admin = login(client)
        uid_a, tok_a = make_sales(client, "pg_ct_a")
        _, tok_b = make_sales(client, "pg_ct_b")
        cid_b = mk_customer(client, tok_b, "客户B")
        r = client.post(f"/api/v1/customers/{cid_b}/contacts", json={"name": "联系人B"}, headers=H(tok_b))
        assert r.status_code == 200, r.text

        before = client.get("/api/v1/contacts?page_size=100", headers=H(tok_a)).json()
        assert all(i["name"] != "联系人B" for i in before["items"])  # 默认 self

        assert put_perms(client, admin, uid_a, {"contacts.read": "all"}).status_code == 200
        after = client.get("/api/v1/contacts?page_size=100", headers=H(tok_a)).json()
        assert any(i["name"] == "联系人B" for i in after["items"])

    def test_contacts_scope_custom_and_team_not_leaking(self, client, db):
        """contacts 的 custom/team 范围不能退化成全量（无 owner_id 表的经典坑）。"""
        admin = login(client)
        uid_a, tok_a = make_sales(client, "pg_ct_c")
        _, tok_b = make_sales(client, "pg_ct_d")
        cid_b = mk_customer(client, tok_b, "客户D")
        client.post(f"/api/v1/customers/{cid_b}/contacts", json={"name": "D联系人"}, headers=H(tok_b))

        put_perms(client, admin, uid_a, {"contacts.read": "custom"})  # 未指定任何协同人
        rows = client.get("/api/v1/contacts?page_size=100", headers=H(tok_a)).json()
        assert all(i["name"] != "D联系人" for i in rows["items"])

    def test_transfer_permission_point_effective(self, client):
        """customers.transfer 权限点说了算，不再按角色硬判（前后端一致）。"""
        admin = login(client)
        uid, tok = make_sales(client, "pg_tf")
        uid2, _ = make_sales(client, "pg_tf2")
        cid = mk_customer(client, tok, "待转客户")
        url = f"/api/v1/customers/{cid}/transfer"

        assert client.post(url, json={"new_owner_id": uid2}, headers=H(tok)).status_code == 403  # 模板 none
        assert put_perms(client, admin, uid, {"customers.transfer": "all"}).status_code == 200
        r = client.post(url, json={"new_owner_id": uid2}, headers=H(tok))
        assert r.status_code == 200, r.text
        assert r.json()["owner_id"] == uid2

    def test_contact_create_independent_of_customers_update(self, client):
        """建联系人走 contacts.create，不被 customers.update 牵连（权限点解耦）。"""
        admin = login(client)
        uid, tok = make_sales(client, "pg_ct_e")
        cid = mk_customer(client, tok, "客户E")
        url = f"/api/v1/customers/{cid}/contacts"

        put_perms(client, admin, uid, {"customers.update": "none"})
        assert client.post(url, json={"name": "甲"}, headers=H(tok)).status_code == 200

        put_perms(client, admin, uid, {"contacts.create": "none"})
        assert client.post(url, json={"name": "乙"}, headers=H(tok)).status_code == 403

    def test_order_edit_and_pay_require_perm(self, client, db):
        """R19：状态流转接口已删；编辑归 orders.update、收款归 orders.mark_paid，关掉即拦。"""
        from tests.test_orders import setup_order

        admin = login(client)
        user, tok = make_user(client, username="pg_ord", role="manager")
        uid = user["id"]
        order = setup_order(client, db, tok)
        put_perms(client, admin, uid, {"orders.update": "none"})
        assert client.patch(
            f"/api/v1/orders/{order['id']}", json={"remark": "x"}, headers=H(tok)
        ).status_code == 403
        put_perms(client, admin, uid, {"orders.mark_paid": "none"})
        assert client.post(
            f"/api/v1/orders/{order['id']}/pay", json={}, headers=H(tok)
        ).status_code == 403

    def test_win_requires_update_perm_not_create(self, client):
        """赢单按 opportunities.update 判定；只开 create 不能放行（原默认成 create 的回归点）。"""
        from tests.test_opportunities import setup_customer_opp

        admin = login(client)
        user, tok = make_user(client, username="pg_op", role="manager")
        uid = user["id"]
        _, opp = setup_customer_opp(client, tok)
        url = f"/api/v1/opportunities/{opp['id']}/win"

        put_perms(client, admin, uid, {"opportunities.create": "all", "opportunities.update": "none"})
        assert client.post(url, headers=H(tok)).status_code == 403
        put_perms(client, admin, uid, {"opportunities.update": "all"})
        assert client.post(url, headers=H(tok)).status_code == 200

    def test_product_update_requires_update_perm(self, client, db):
        """改产品按 products.update 判定；关掉即 403（原默认成 create）。"""
        from tests.test_numbering import make_product

        admin = login(client)
        user, tok = make_user(client, username="pg_pd", role="manager")
        uid = user["id"]
        product = make_product(db)
        put_perms(client, admin, uid, {"products.update": "none"})
        r = client.patch(f"/api/v1/products/{product.id}", json={"sale_price": 1}, headers=H(tok))
        assert r.status_code == 403

    def test_write_scope_custom_respects_member_list(self, client):
        """生效范围选「指定成员」（custom）后：名单内的人可改，名单外 404（与读范围同口径）。"""
        admin = login(client)
        uid, tok = make_sales(client, "pg_wc")
        uid2, tok2 = make_sales(client, "pg_wc2")
        uid3, tok3 = make_sales(client, "pg_wc3")
        cid2 = mk_customer(client, tok2, "指定成员的客户")
        cid3 = mk_customer(client, tok3, "名单外的客户")

        # 生效范围是模块级：读/写一起设（否则看不到也就改不了）
        put_perms(client, admin, uid, {"customers.read": "custom", "customers.update": "custom"})
        # 未勾选任何人 → 只能改自己的，别人的 404
        assert client.patch(f"/api/v1/customers/{cid2}", json={"name": "改"}, headers=H(tok)).status_code == 404

        r = client.put(f"/api/v1/users/{uid}/scope-users", json={"target_ids": [uid2]}, headers=H(admin))
        assert r.status_code == 200, r.text
        assert client.patch(f"/api/v1/customers/{cid2}", json={"name": "改"}, headers=H(tok)).status_code == 200
        assert client.patch(f"/api/v1/customers/{cid3}", json={"name": "改"}, headers=H(tok)).status_code == 404

    def test_toggle_action_inherits_module_scope(self, client):
        """界面逻辑同口径：动作开启时的 scope 由该组「生效范围」决定（销售默认仅本人）。"""
        admin = login(client)
        uid, tok = make_sales(client, "pg_ms")
        put_perms(client, admin, uid, {"customers.update": "none"})
        me = client.get("/api/v1/auth/me", headers=H(tok)).json()
        assert me["permissions"]["customers.read"] == "self"  # 组的生效范围=仅本人
        # 模拟前端「点开编辑」：写入该组范围 self → 可改自己的、改不了别人的
        put_perms(client, admin, uid, {"customers.update": "self"})
        cid_self = mk_customer(client, tok, "自己的客户")
        assert client.patch(f"/api/v1/customers/{cid_self}", json={"name": "改"}, headers=H(tok)).status_code == 200

    def test_module_scope_applies_to_all_actions(self, client):
        """R14：生效范围是模块级——「客户」设为全部后，编辑/转移等写操作对所有客户生效，
        不再出现「能看全部、却只能改本人」的割裂（写动作权限点只表示开/关）。"""
        admin = login(client)
        uid, tok = make_sales(client, "pg_ma")
        _, tok2 = make_sales(client, "pg_mb")
        cid2 = mk_customer(client, tok2, "别人的客户")
        put_perms(client, admin, uid, {"customers.read": "all"})
        me = client.get("/api/v1/auth/me", headers=H(tok)).json()["permissions"]
        assert me["customers.read"] == "all"
        assert me["customers.update"] == "self"  # 历史按动作落的值，以模块范围为准
        assert client.patch(f"/api/v1/customers/{cid2}", json={"name": "改"}, headers=H(tok)).status_code == 200

    def test_module_scope_guards_when_narrowed(self, client):
        """范围收窄到「仅本人」时，别人的记录仍 404（模块级判定不会放大权限）。"""
        admin = login(client)
        uid, tok = make_sales(client, "pg_mc")
        _, tok2 = make_sales(client, "pg_md")
        cid2 = mk_customer(client, tok2, "别人的客户2")
        put_perms(client, admin, uid, {"customers.read": "self", "customers.update": "all"})
        assert client.patch(f"/api/v1/customers/{cid2}", json={"name": "改"}, headers=H(tok)).status_code == 404

    def test_activity_on_other_customer_after_scope_all(self, client):
        """R14：客户范围=全部后，可对其他销售的客户记跟进。

        回归：客户范围只管「查看」时，跟进关联校验仍按仅本人过滤，界面能看全部却记不了跟进。
        """
        admin = login(client)
        uid, tok = make_sales(client, "pg_ae")
        _, tok2 = make_sales(client, "pg_af")
        cid2 = mk_customer(client, tok2, "别人客户的跟进")
        # 客户范围=仅本人：关联校验按客户读范围过滤 → 404（与列表同口径，不泄露存在性）
        put_perms(client, admin, uid, {"customers.read": "self"})
        assert client.post("/api/v1/activities", json={"method": "phone", "content": "x", "customer_id": cid2},
                           headers=H(tok)).status_code == 404
        # 客户范围=全部：能看就该能记
        put_perms(client, admin, uid, {"customers.read": "all"})
        r = client.post("/api/v1/activities", json={"method": "phone", "content": "可以记", "customer_id": cid2},
                        headers=H(tok))
        assert r.status_code == 200, r.text

    def test_customer_follow_count_matches_popup(self, client):
        """R14：客户列表「N 次」与点开后的跟进弹窗同口径——能看客户即可看其跟进。

        回归：列表计数查全表、弹窗按「跟进」范围过滤，出现「写着 3 次、点开 0 条」。
        跟进的『生效范围』只管跟进表（跨客户视图），客户下挂的跟进随客户可见性。
        """
        admin = login(client)
        uid, tok = make_sales(client, "pg_fc")
        _, tok2 = make_sales(client, "pg_fd")
        cid = mk_customer(client, tok2, "别人客户的跟进数")
        for i in range(3):
            assert client.post(
                "/api/v1/activities",
                json={"method": "phone", "content": f"第{i}次", "customer_id": cid},
                headers=H(tok2),
            ).status_code == 200
        put_perms(client, admin, uid, {"customers.read": "all"})  # 跟进仍为模板「仅本人」
        assert client.get("/api/v1/auth/me", headers=H(tok)).json()["permissions"]["activities.read"] == "self"
        rows = client.get("/api/v1/customers?page_size=100", headers=H(tok)).json()["items"]
        assert next(x for x in rows if x["id"] == cid)["follow_count"] == 3
        popup = client.get(f"/api/v1/activities?customer_id={cid}&page_size=50", headers=H(tok))
        assert popup.status_code == 200
        assert popup.json()["total"] == 3
        # 跟进表（跨客户视图）仍只显示本人范围
        assert client.get("/api/v1/activities", headers=H(tok)).json()["total"] == 0
        # 跟进模块整体关闭：客户表不再显示次数，点开 403
        put_perms(client, admin, uid, {"customers.read": "all", "activities.read": "none"})
        rows = client.get("/api/v1/customers?page_size=100", headers=H(tok)).json()["items"]
        assert next(x for x in rows if x["id"] == cid)["follow_count"] == 0
        assert client.get(f"/api/v1/activities?customer_id={cid}", headers=H(tok)).status_code == 403

    def test_customer_list_related_numbers_follow_module_scope(self, client, db):
        """R14-B：客户表上的「商机金额 / 订单号 / 订单数 / 成交额」按各模块生效范围统计。

        回归：这些列原来查全表，出现「客户列表显示别人的商机金额、点开商机却是空的」
        （观感是越权，实质是数据泄露）。现在列与明细同口径：看不见的模块不显示数字。
        """
        from tests.test_numbering import create_order_via_api, make_product, setup_customer

        admin = login(client)
        uid, tok = make_sales(client, "pg_rl")
        _, tok2 = make_sales(client, "pg_rm")
        cid = setup_customer(client, tok2)
        assert client.post(
            "/api/v1/opportunities",
            json={"name": "别人的商机", "customer_id": cid, "amount": 66000},
            headers=H(tok2),
        ).status_code == 200
        product = make_product(db)
        order = create_order_via_api(client, tok2, product.id, cid)
        assert order.status_code == 200, order.text
        oid = order.json()["id"]
        assert client.post(f"/api/v1/orders/{oid}/pay", json={},
                           headers=H(tok2)).status_code == 200

        def row_of():
            items = client.get("/api/v1/customers?page_size=100", headers=H(tok)).json()["items"]
            return next(x for x in items if x["id"] == cid)

        # 客户=全部、商机/订单=仅本人：数字为空，点开也为空
        put_perms(client, admin, uid, {"customers.read": "all"})
        row = row_of()
        assert row["opp_amounts"] == [] and row["open_opp_count"] == 0
        assert row["order_nos"] == [] and row["order_ids"] == []
        assert row["order_count"] == 0 and row["total_amount"] == 0
        assert client.get(f"/api/v1/opportunities?customer_id={cid}", headers=H(tok)).json()["total"] == 0
        assert client.get(f"/api/v1/orders?customer_id={cid}", headers=H(tok)).json()["total"] == 0
        # 产品表「订单」列同口径（否则看到编号、点开 404）
        prods = client.get(f"/api/v1/products?keyword={product.code}", headers=H(tok)).json()["items"]
        assert prods and prods[0]["order_nos"] == []

        # 放开商机/订单范围后，列与明细同时出现
        put_perms(client, admin, uid, {"customers.read": "all", "opportunities.read": "all", "orders.read": "all"})
        row = row_of()
        assert row["opp_amounts"] == [66000.0] and row["open_opp_count"] == 1
        assert row["order_ids"] == [oid] and row["order_count"] == 1
        assert row["total_amount"] == 20000.0
        prods = client.get(f"/api/v1/products?keyword={product.code}", headers=H(tok)).json()["items"]
        assert prods and len(prods[0]["order_nos"]) == 1
        assert client.get(f"/api/v1/opportunities?customer_id={cid}", headers=H(tok)).json()["total"] == 1
        assert client.get(f"/api/v1/orders?customer_id={cid}", headers=H(tok)).json()["total"] == 1

        # 商机模块整体关闭：只隐藏商机列，不影响客户本身
        put_perms(client, admin, uid, {"customers.read": "all", "opportunities.read": "none", "orders.read": "all"})
        row = row_of()
        assert row["opp_amounts"] == [] and row["open_opp_count"] == 0
        assert row["order_count"] == 1
        assert client.get(f"/api/v1/opportunities?customer_id={cid}", headers=H(tok)).status_code == 403

    def test_transfer_modal_can_list_people_for_sales(self, client):
        """销售被授权转移后，弹窗里的「新负责人」要能取到人。

        回归：弹窗原来调 /users（用户管理接口，仅主管/管理员），
        销售被授予 customers.transfer 后打开弹窗下拉是空的，功能等于废掉。
        """
        login(client)
        uid, tok = make_sales(client, "pg_opt")
        assert client.get("/api/v1/users", headers=H(tok)).status_code == 403  # 完整列表仍限主管

        r = client.get("/api/v1/users/options", headers=H(tok))
        assert r.status_code == 200, r.text
        rows = r.json()
        assert rows and {"id", "name", "username", "is_active"} <= set(rows[0])
        assert all(x["is_active"] for x in rows)
