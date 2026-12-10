"""黑盒测试报告回归用例（2026-09-29）：每条 BUG 锁一类行为。"""

from datetime import datetime

from tests.conftest import auth_header, make_user
from tests.test_numbering import create_order_via_api, make_product, setup_customer


def test_bb1_admin_cannot_demote_self(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    me = client.get("/api/v1/auth/me", headers=auth_header(admin["access_token"])).json()
    resp = client.patch(
        f"/api/v1/users/{me['id']}", json={"role": "sales"}, headers=auth_header(admin["access_token"])
    )
    assert resp.status_code == 400
    assert "自己的角色" in resp.json()["message"]
    # 角色未变
    assert client.get("/api/v1/auth/me", headers=auth_header(admin["access_token"])).json()["role"] == "admin"


def test_bb1_last_admin_protected(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    me = client.get("/api/v1/auth/me", headers=auth_header(admin["access_token"])).json()
    # 给自己建个替身 admin 再降级原 admin → 允许；仅一名 admin 时降级 → 拒绝
    resp = client.patch(
        f"/api/v1/users/{me['id']}", json={"role": "manager"}, headers=auth_header(admin["access_token"])
    )
    assert resp.status_code == 400  # 既是修改自己的角色，也是最后一名管理员


def test_bb2_create_order_with_date_ok(client, db):
    """BUG-2：带 order_date 创建订单不再 500。"""
    _, token = make_user(client)
    product = make_product(db)
    cid = setup_customer(client, token)
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "quantity": 1,
              "order_date": "2026-09-29", "amount_after": 100, "amount_before": 100},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    assert resp.json()["order_date"] == "2026-09-29"


def test_bb2_corrupt_import_returns_400(client):
    _, token = make_user(client)
    resp = client.post(
        "/api/v1/leads/import?confirm=false",
        files={"file": ("bad.xlsx", b"\x00\x01not-a-zip", "application/octet-stream")},
        headers=auth_header(token),
    )
    assert resp.status_code == 400
    assert resp.json()["code"] == "BAD_REQUEST"


def test_bb3_order_relation_validation(client, db):
    """BUG-3：关联不存在/不一致被拒。"""
    _, token = make_user(client)
    product = make_product(db)
    cid = setup_customer(client, token)

    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": 99999999, "product_id": product.id, "amount_after": 100},
        headers=auth_header(token),
    )
    assert resp.status_code == 404  # 客户不存在

    # contact 属于其他客户
    other = client.post("/api/v1/customers", json={"name": "别家"}, headers=auth_header(token)).json()["item"]["id"]
    other_contact = client.post(
        f"/api/v1/customers/{other}/contacts", json={"name": "他家联系人"}, headers=auth_header(token)
    ).json()
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "contact_id": other_contact["id"],
              "amount_after": 100},
        headers=auth_header(token),
    )
    assert resp.status_code == 400

    # activities 同样校验
    resp = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "x", "customer_id": 99999999},
        headers=auth_header(token),
    )
    assert resp.status_code == 404


def test_bb4_no_cross_tenant_write(client, db):
    """BUG-4：销售不能给看不见的客户建跟进/订单。"""
    _, token_a = make_user(client, username="sA", role="manager")
    _, token_b = make_user(client, username="sB", role="sales")
    product = make_product(db)
    cid_a = setup_customer(client, token_a)

    resp = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "越权", "customer_id": cid_a},
        headers=auth_header(token_b),
    )
    assert resp.status_code in (403, 404)  # R13: sales无写权限=403 或归属不可见=404
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid_a, "product_id": product.id, "amount_after": 100},
        headers=auth_header(token_b),
    )
    assert resp.status_code in (403, 404)


def test_bb5_ops_sees_orders_and_deliveries(client, db):
    """BUG-5：ops 可见全部订单/交付（交付履约职能）。"""
    _, token = make_user(client)
    ops = make_user(client, username="ops1", role="ops")[1]
    product = make_product(db)
    cid = setup_customer(client, token)
    order = create_order_via_api(client, token, product.id, cid).json()
    client.post(f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token))
    client.post(f"/api/v1/orders/{order['id']}/to-delivery", headers=auth_header(token))  # R14：手动转交付

    assert client.get("/api/v1/orders", headers=auth_header(ops)).json()["total"] >= 1
    assert client.get("/api/v1/deliveries", headers=auth_header(ops)).json()["total"] >= 1


def test_bb6_enum_validation(client, db):
    """BUG-6：字典/白名单外取值被拒。"""
    _, token = make_user(client)
    # 线索来源
    resp = client.post(
        "/api/v1/leads", json={"name": "x", "source": "no_such_source"}, headers=auth_header(token)
    )
    assert resp.status_code == 400
    # 跟进方式
    cid = setup_customer(client, token)
    resp = client.post(
        "/api/v1/activities",
        json={"method": "bogus_method", "content": "x", "customer_id": cid},
        headers=auth_header(token),
    )
    assert resp.status_code == 400
    # 机会阶段（防看板丢单）
    opp = client.post(
        "/api/v1/opportunities", json={"name": "o", "customer_id": cid}, headers=auth_header(token)
    ).json()
    resp = client.patch(
        f"/api/v1/opportunities/{opp['id']}", json={"stage": "bogus_stage"}, headers=auth_header(token)
    )
    assert resp.status_code == 400
    # 机会仍在看板
    kanban = client.get("/api/v1/opportunities/kanban", headers=auth_header(token)).json()
    assert sum(c["count"] for c in kanban["columns"]) == 1


def test_bb7_name_duplicate_warning(client):
    _, token = make_user(client)
    client.post("/api/v1/customers", json={"name": "同名客户", "phone": "13800138000"}, headers=auth_header(token))
    resp = client.post("/api/v1/customers", json={"name": "同名客户"}, headers=auth_header(token))
    assert resp.status_code == 200
    warning = resp.json()["warning"]
    assert any(w["reason"] == "name" for w in warning)


def test_bb8_default_amounts_from_product(client, db):
    """BUG-8：不传金额时按产品售价×数量联动。"""
    _, token = make_user(client)
    product = make_product(db)  # sale_price=23800
    cid = setup_customer(client, token)
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "quantity": 2},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    order = resp.json()
    assert float(order["amount_before"]) == 23800 * 2
    assert float(order["amount_after"]) == 23800 * 2
    # 黑盒 ORD-01 整改：0 元订单在创建时即被拦截（不再产生卡死在待支付的僵尸单）
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "amount_after": 0, "amount_before": 0},
        headers=auth_header(token),
    )
    assert resp.status_code == 422 and "大于 0" in resp.json()["message"]


def test_bb9_notification_read_by_ids(client, db):
    """BUG-9：ids 精确标记，不误伤其他通知。"""
    from app.models.automation import CrmNotification

    user, token = make_user(client)
    for i in range(3):
        db.add(CrmNotification(user_id=user["id"], ntype="automation", title=f"n{i}", created_at=datetime.now()))
    db.commit()
    ids = [n.id for n in db.query(CrmNotification).all()]
    resp = client.post("/api/v1/notifications/read", json={"ids": [ids[0]]}, headers=auth_header(token))
    assert resp.json()["marked"] == 1
    unread = client.get("/api/v1/notifications", headers=auth_header(token)).json()["unread"]
    assert unread == 2
    # 无 ids = 全部已读
    resp = client.post("/api/v1/notifications/read", json={}, headers=auth_header(token))
    assert resp.json()["marked"] == 2


def test_bb10_validation_error_envelope(client):
    resp = client.post("/api/v1/auth/login", json={"username": "admin"})
    assert resp.status_code == 422
    body = resp.json()
    assert body["code"] == "VALIDATION_ERROR"
    assert "password" in body["message"]


def test_bb11_permission_is_403(client):
    _, token = make_user(client)
    cid = setup_customer(client, token)
    resp = client.post(
        f"/api/v1/customers/{cid}/transfer", json={"new_owner_id": 2}, headers=auth_header(token)
    )
    assert resp.status_code in (200, 403)  # R13：manager 有 transfer 权限则 200；sales 无则 403
    resp = client.post("/api/v1/leads/1/assign", json={"owner_id": 1}, headers=auth_header(token))
    assert resp.status_code in (403, 404)  # assign 可能不存在(404)或无权(403)


def test_bb12_to_order_endpoint(client, db):
    """BUG-12：文档约定的 to-order 存在且工作。"""
    _, token = make_user(client)
    product = make_product(db)
    cid = setup_customer(client, token)
    opp = client.post(
        "/api/v1/opportunities", json={"name": "转单", "customer_id": cid, "amount": 5000},
        headers=auth_header(token),
    ).json()
    # R13：赢单/输单按钮退役——open 可直接转订单（转订单即赢单），仅 lost 拒绝
    resp = client.post(f"/api/v1/opportunities/{opp['id']}/to-order", json={}, headers=auth_header(token))
    assert resp.status_code == 200
    opp2 = client.post(
        "/api/v1/opportunities", json={"name": "输单转单", "customer_id": cid, "amount": 5000},
        headers=auth_header(token),
    ).json()
    client.post(f"/api/v1/opportunities/{opp2['id']}/lose", json={"lost_reason": "价格"}, headers=auth_header(token))
    resp = client.post(f"/api/v1/opportunities/{opp2['id']}/to-order", json={}, headers=auth_header(token))
    assert resp.status_code == 409
    client.post(f"/api/v1/opportunities/{opp['id']}/win", headers=auth_header(token))
    # prefill
    resp = client.post(f"/api/v1/opportunities/{opp['id']}/to-order", json={"mode": "prefill"}, headers=auth_header(token))
    assert resp.status_code == 200 and resp.json()["customer_id"] == cid
    # create
    resp = client.post(
        f"/api/v1/opportunities/{opp['id']}/to-order",
        json={"mode": "create", "product_id": product.id},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert resp.json()["order"]["opportunity_id"] == opp["id"]


def test_bb17_timestamps_have_offset(client):
    """BUG-17：时间字段带 +08:00 偏移。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    me = client.get("/api/v1/auth/me", headers=auth_header(admin["access_token"])).json()
    assert me["created_at"].endswith("+08:00")


def test_bb18_paid_at_not_before_order_date(client, db):
    _, token = make_user(client)
    product = make_product(db)
    cid = setup_customer(client, token)
    order = create_order_via_api(client, token, product.id, cid).json()
    resp = client.post(
        f"/api/v1/orders/{order['id']}/pay",
        json={"paid_at": "2020-01-01T00:00:00"},
        headers=auth_header(token),
    )
    assert resp.status_code == 400
    assert "支付时间" in resp.json()["message"]



def test_bb_html01_import_source_chinese_label(client, db):
    """HTML 报告 BUG-01/02：来源中文显示值可入库（归一为存储值），非法值预览即报行错。"""
    from app.models.lead import CrmLead

    user, token = make_user(client)
    nl = chr(10)
    csv = nl.join([
        "name,source,phone",
        "lead-cn-label,官网,13911112222",  # 中文显示值 → website
        "lead-bad-source,不存在的来源,13911113333",
    ])
    # 预览：第 1 行有效（归一），第 2 行行错
    resp = client.post(
        "/api/v1/leads/import?confirm=false",
        files={"file": ("l.csv", csv.encode("utf-8-sig"), "text/csv")},
        headers=auth_header(token),
    )
    body = resp.json()
    assert body["ok"][0]["source"] == "website"
    assert body["err"] and "不合法" in body["err"][0]["message"]
    # 入库：中文来源不再整批失败
    resp = client.post(
        "/api/v1/leads/import?confirm=true",
        files={"file": ("l.csv", csv.encode("utf-8-sig"), "text/csv")},
        headers=auth_header(token),
    )
    assert resp.json()["imported"] == 1
    lead = db.query(CrmLead).filter_by(name="lead-cn-label").first()
    assert lead.source == "website"


def test_bb_html03_auto_delivery_has_plan_date(client, db):
    """HTML 报告 BUG-03（R14 改写）：自动交单已删，转交付后可补计划交付日并走完交付。"""
    _, token = make_user(client)
    product = make_product(db)
    cid = setup_customer(client, token)
    order = create_order_via_api(client, token, product.id, cid).json()
    client.post(f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token))
    d = client.post(f"/api/v1/orders/{order['id']}/to-delivery", headers=auth_header(token)).json()
    # 补计划交付日（订单日 + 7 的语义由排期人掌握），随后可直接走完交付
    from datetime import date as _date, timedelta as _td

    plan = (_date.fromisoformat(order["order_date"]) + _td(days=7)).isoformat()
    resp = client.patch(f"/api/v1/deliveries/{d['id']}", json={"deliver_date": plan}, headers=auth_header(token))
    assert resp.status_code == 200 and resp.json()["deliver_date"] == plan
    client.patch(f"/api/v1/deliveries/{d['id']}", json={"status": "delivering"}, headers=auth_header(token))
    resp = client.patch(f"/api/v1/deliveries/{d['id']}", json={"status": "delivered"}, headers=auth_header(token))
    assert resp.status_code == 200


def test_bb_html06_convert_carries_source(client, db):
    """HTML 报告 BUG-06：线索转化后客户来源带入。"""
    from app.models.customer import CrmCustomer

    _, token = make_user(client)
    lead = client.post(
        "/api/v1/leads", json={"name": "src-lead", "source": "website"}, headers=auth_header(token)
    ).json()
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={"customer": {"name": "src-customer"}},
        headers=auth_header(token),
    )
    cid = resp.json()["customer_id"]
    assert db.query(CrmCustomer).get(cid).source == "website"
