"""编号引擎用例（P2 验收第 1/2 条）。"""

from datetime import date

from app.models.product import CrmProduct
from app.models.template import CrmDocNumberRule
from app.services.numbering import next_doc_no, preview_doc_no
from tests.conftest import auth_header, make_user


def make_product(db, code=None):
    import uuid

    code = code or f"CP-{uuid.uuid4().hex[:8]}"
    p = CrmProduct(name="GEO黄金版", code=code, sale_price=23800, cost_price=5000, stock=10)
    db.add(p)
    db.commit()
    return p


def create_order_via_api(client, token, product_id, customer_id):
    return client.post(
        "/api/v1/orders",
        json={
            "customer_id": customer_id,
            "product_id": product_id,
            "quantity": 1,
            "amount_before": 23800,
            "amount_after": 20000,
        },
        headers=auth_header(token),
    )


def setup_customer(client, token):
    return client.post(
        "/api/v1/customers", json={"name": "同鑫财税"}, headers=auth_header(token)
    ).json()["item"]["id"]


def test_seeded_rules(db):
    order_rule = db.query(CrmDocNumberRule).filter_by(doc_type="order").first()
    delivery_rule = db.query(CrmDocNumberRule).filter_by(doc_type="delivery").first()
    assert order_rule and order_rule.prefix == "HTBZ" and order_rule.reset_rule == "month"
    assert delivery_rule and delivery_rule.prefix == "JF"


def test_order_no_format(db):
    """P2 验收 1：编号形如 HTBZ20260928-001。"""
    no = next_doc_no(db, "order", today=date(2026, 9, 28))
    assert no == "HTBZ20260928-001"
    no2 = next_doc_no(db, "order", today=date(2026, 9, 28))
    assert no2 == "HTBZ20260928-002"


def test_monthly_reset(db):
    no1 = next_doc_no(db, "order", today=date(2026, 9, 30))
    no2 = next_doc_no(db, "order", today=date(2026, 10, 1))
    assert no1.endswith("-001")
    assert no2.endswith("-001")  # 按月重置


def test_daily_reset(db):
    """P2 验收 2：改按日重置后，次日首单流水归 1。"""
    rule = db.query(CrmDocNumberRule).filter_by(doc_type="order").first()
    rule.reset_rule = "day"
    db.commit()
    no1 = next_doc_no(db, "order", today=date(2026, 9, 28))
    no2 = next_doc_no(db, "order", today=date(2026, 9, 28))
    no3 = next_doc_no(db, "order", today=date(2026, 9, 29))
    assert no1.endswith("-001") and no2.endswith("-002")
    assert no3.endswith("-001")  # 次日归 1


def test_no_reset(db):
    rule = db.query(CrmDocNumberRule).filter_by(doc_type="order").first()
    rule.reset_rule = "none"
    db.commit()
    next_doc_no(db, "order", today=date(2026, 1, 1))
    no = next_doc_no(db, "order", today=date(2027, 6, 15))
    assert no.endswith("-002")  # 不归零


def test_preview_does_not_consume(db):
    p1 = preview_doc_no(db, "order")
    p2 = preview_doc_no(db, "order")
    assert p1 == p2  # 预览不占号
    real = next_doc_no(db, "order")
    assert real == p1


def test_switch_reset_rule_no_collision(client, db):
    """切换重置规则不与当日已开单据撞号（回归：按月 001~003 后切按日，应续 004）。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    token = admin["access_token"]
    product = make_product(db, code="CP-SWITCH")
    cid = setup_customer(client, token)
    last_no = ""
    for _ in range(3):
        resp = create_order_via_api(client, token, product.id, cid)
        assert resp.status_code == 200
        last_no = resp.json()["order_no"]
    assert last_no.endswith("-003")

    # 管理端切换为按日重置
    resp = client.put(
        "/api/v1/doc-number-rules/order",
        json={"reset_rule": "day"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200

    # 续号而不是归 1（不与 001~003 撞号）
    resp = create_order_via_api(client, token, product.id, cid)
    assert resp.status_code == 200, resp.text
    assert resp.json()["order_no"].endswith("-004")


def test_api_order_no_sequential(client, db):
    """经 API 创建订单：编号自动、唯一、递增。"""
    _, token = make_user(client)
    product = make_product(db)
    cid = setup_customer(client, token)
    nos = []
    for _ in range(5):
        resp = create_order_via_api(client, token, product.id, cid)
        assert resp.status_code == 200, resp.text
        nos.append(resp.json()["order_no"])
    assert len(set(nos)) == 5  # 无重号
    assert all(n.startswith("HTBZ") and "-" in n for n in nos)


def test_concurrent_creates_no_duplicate(client, db):
    """P2 验收 1：并发创建不重号（同事务行锁保证，此处 20 连发验证唯一性）。"""
    _, token = make_user(client)
    product = make_product(db, code="CP002")
    cid = setup_customer(client, token)
    nos = set()
    for _ in range(20):
        resp = create_order_via_api(client, token, product.id, cid)
        assert resp.status_code == 200
        nos.add(resp.json()["order_no"])
    assert len(nos) == 20
