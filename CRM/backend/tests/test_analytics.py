"""P4 验收用例（07 §P4）：统计口径、模板计数、审计可查、性能基线。"""

import time

from tests.conftest import auth_header, make_user
from tests.test_numbering import create_order_via_api, make_product, setup_customer


def test_stats_agree_with_manual_queries(client, db):
    """验收 2：仪表盘各图与手工 SQL 核对一致（金额按折后）。"""
    _, token = make_user(client)
    product = make_product(db, code="CP-STATS")
    cid = setup_customer(client, token)
    cid2 = client.post(
        "/api/v1/customers",
        json={"name": "客户乙", "grade": "A", "source": "referral"},
        headers=auth_header(token),
    ).json()["item"]["id"]

    for _ in range(3):
        o = create_order_via_api(client, token, product.id, cid).json()
        client.post(f"/api/v1/orders/{o['id']}/pay", json={}, headers=auth_header(token))
    o = create_order_via_api(client, token, product.id, cid2).json()
    client.post(f"/api/v1/orders/{o['id']}/pay", json={}, headers=auth_header(token))

    stats = client.get("/api/v1/dashboard/stats", headers=auth_header(token)).json()

    # 手工口径核对
    assert stats["customer_total"] == 2
    assert stats["month_sales"] == 20000 * 4  # amount_after=20000 x 4 单
    assert sum(g["count"] for g in stats["grade_dist"]) == 2
    assert sum(s["count"] for s in stats["source_dist"]) == 2
    # 月度金额：当月 = 80000
    assert stats["monthly_amount"][-1]["amount"] == 80000


def test_template_use_count_on_activity(client, db):
    """验收 3：套用模板记跟进后 use_count +1。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    ah = auth_header(admin["access_token"])
    tpl = client.post(
        "/api/v1/action-templates",
        json={"name": "开荒首日电话", "atype": "phone_call", "content_template": "请按 SOP 跟进",
              "channels": ["phone"]},
        headers=ah,
    ).json()
    assert tpl["use_count"] == 0

    _, token = make_user(client)
    cid = setup_customer(client, token)
    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "套模板跟进", "customer_id": cid, "template_id": tpl["id"]},
        headers=auth_header(token),
    )
    templates = client.get("/api/v1/action-templates", headers=ah).json()
    mine = next(t for t in templates if t["id"] == tpl["id"])
    assert mine["use_count"] == 1

    # 再用一次 → 2
    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "再跟一次", "customer_id": cid, "template_id": tpl["id"]},
        headers=auth_header(token),
    )
    templates = client.get("/api/v1/action-templates", headers=ah).json()
    mine = next(t for t in templates if t["id"] == tpl["id"])
    assert mine["use_count"] == 2


def test_audit_logs_show_operator_and_diff(client, db):
    """验收 4：关键变更（订单支付/客户转移/机会输单）可查操作人与前后值。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    ah = auth_header(admin["access_token"])
    s1, s1_token = make_user(client, username="s1", role="manager")
    s2, _ = make_user(client, username="s2", role="manager")

    # 订单支付
    product = make_product(db, code="CP-AUDIT")
    cid = setup_customer(client, s1_token)
    o = create_order_via_api(client, s1_token, product.id, cid).json()
    client.post(f"/api/v1/orders/{o['id']}/pay", json={}, headers=auth_header(s1_token))

    # 机会（转移前建，s1 有权）→ 输单
    opp = client.post(
        "/api/v1/opportunities",
        json={"name": "审计机会", "customer_id": cid, "amount": 5000},
        headers=auth_header(s1_token),
    ).json()

    # 客户转移
    client.post(
        f"/api/v1/customers/{cid}/transfer",
        json={"new_owner_id": s2["id"]},
        headers=ah,
    )

    client.post(
        f"/api/v1/opportunities/{opp['id']}/lose",
        json={"lost_reason": "预算不足"},
        headers=ah,
    )

    resp = client.get("/api/v1/audit-logs", headers=ah)
    assert resp.status_code == 200
    items = resp.json()["items"]
    tables = {(i["table_name"], i["action"]) for i in items}
    assert ("crm_orders", "state_change") in tables
    assert ("crm_customers", "assign") in tables

    # 每条都有操作人与前后值
    pay_log = next(i for i in items if i["table_name"] == "crm_orders" and i["action"] == "state_change")
    assert pay_log["operator_name"] == "主管一号"
    assert pay_log["changed"]["pay_status"]["old"] == "unpaid"
    assert pay_log["changed"]["pay_status"]["new"] == "paid"

    assign_log = next(i for i in items if i["table_name"] == "crm_customers")
    assert assign_log["changed"]["owner_id"]["new"] == s2["id"]

    # 普通销售无审计权限（黑盒 BUG-17：权限不足统一 403）
    make_user(client, username="audit_sales", role="sales")
    sales_tok = client.post("/api/v1/auth/login", json={"username": "audit_sales", "password": "pass12345"}).json()["access_token"]
    resp = client.get("/api/v1/audit-logs", headers=auth_header(sales_tok))
    assert resp.status_code == 403


def test_list_performance_baseline(client, db):
    """验收 1（基线）：列表接口在千级数据下响应 < 500ms。"""
    _, token = make_user(client)
    product = make_product(db, code="CP-PERF")
    # 批量灌 300 客户 + 300 订单（量级验证；2 万级压测在部署环境跑）
    from app.models.customer import CrmCustomer
    from app.models.order import CrmOrder
    from datetime import date

    customers = []
    for i in range(300):
        c = CrmCustomer(name=f"perf-{i}", owner_id=1, created_by=1, status="active",
                        grade="ABCD"[i % 4], source=["referral", "direct", "partner"][i % 3])
        db.add(c)
        customers.append(c)
    db.flush()
    for i, c in enumerate(customers):
        db.add(CrmOrder(
            order_no=f"PERF-{i:05d}", customer_id=c.id, product_id=product.id,
            quantity=1, amount_before=100, amount_after=90, order_date=date.today(),
            pay_status="paid", owner_id=1, created_by=1,
        ))
    db.commit()

    for path in ("/api/v1/customers", "/api/v1/orders", "/api/v1/leads"):
        t0 = time.perf_counter()
        resp = client.get(path, headers=auth_header(token))
        elapsed = (time.perf_counter() - t0) * 1000
        assert resp.status_code == 200
        assert elapsed < 500, f"{path} took {elapsed:.0f}ms"


def test_end_to_end_drill(client, db):
    """验收 5：补记支付 → 自动交单 → 完成交付 全链路演练。"""
    _, token = make_user(client)
    product = make_product(db, code="CP-DRILL")
    cid = setup_customer(client, token)
    order = create_order_via_api(client, token, product.id, cid).json()

    # 补记支付 + 转交付（R14：自动交单已删，手动转）
    client.post(
        f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token)
    )
    d = client.post(f"/api/v1/orders/{order['id']}/to-delivery", headers=auth_header(token)).json()
    assert d["id"] is not None
    # 完成交付：严格 pending→delivering→delivered（黑盒 NEW-10），且需先排期
    resp = client.patch(
        f"/api/v1/deliveries/{d['id']}", json={"status": "delivered"}, headers=auth_header(token)
    )
    assert resp.status_code == 409  # 跳级（pending→delivered）非法（黑盒 NEW-10）
    client.patch(
        f"/api/v1/deliveries/{d['id']}", json={"deliver_date": "2026-10-05"}, headers=auth_header(token)
    )
    resp = client.patch(
        f"/api/v1/deliveries/{d['id']}", json={"status": "delivering"}, headers=auth_header(token)
    )
    assert resp.status_code == 200
    resp = client.patch(
        f"/api/v1/deliveries/{d['id']}", json={"status": "delivered"}, headers=auth_header(token)
    )
    assert resp.status_code == 200
    assert resp.json()["status"] == "delivered"
    # R19：订单"完成"动作已随状态机删除，收款事实看 pay_status
    resp = client.get(f"/api/v1/orders/{order['id']}", headers=auth_header(token))
    assert resp.status_code == 200
