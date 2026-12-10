"""R11 四阶段重构用例：订单多产品多对多 / 联系人多归属 / 跟进多沟通对象 / 商机意向产品 / 独立联系人页。"""

from tests.conftest import auth_header, make_user


def _mk_customer(client, token, name):
    return client.post("/api/v1/customers", json={"name": name}, headers=auth_header(token)).json()["item"]["id"]


def _mk_product(db, name="R11产品", price=1000, stock=50, ptype="standard"):
    from app.models.product import CrmProduct

    p = CrmProduct(name=name, code=name, ptype=ptype, status="on_sale", sale_price=price, cost_price=10, stock=stock)
    db.add(p)
    db.commit()
    db.refresh(p)
    return p


# ---------- 订单↔产品 多对多 ----------

def test_multi_product_order_and_stock(client, db):
    _, token = make_user(client)
    cid = _mk_customer(client, token, "R11多品客")
    p1 = _mk_product(db, "R11品A", price=1000, stock=10)
    p2 = _mk_product(db, "R11品B", price=2000, stock=5)
    resp = client.post(
        "/api/v1/orders",
        json={
            "customer_id": cid, "product_id": p1.id,  # 兼容字段，将被明细覆盖
            "products": [
                {"product_id": p1.id, "quantity": 2},
                {"product_id": p2.id, "quantity": 1, "price": 1800},
            ],
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    o = resp.json()
    # 明细：2 项，主产品=首个；金额缺省=明细合计 2×1000+1×1800=3800
    assert len(o["products"]) == 2
    assert o["product_id"] == p1.id and o["quantity"] == 2
    assert float(o["amount_after"]) == 3800.0
    assert float(o["contract_amount"]) == 3800.0

    # R11：互联网产品不管理库存——支付成功且库存不再扣减
    r2 = client.post(f"/api/v1/orders/{o['id']}/pay", json={}, headers=auth_header(token))
    assert r2.status_code == 200, r2.text
    db.expire_all()
    from app.models.product import CrmProduct

    a = db.query(CrmProduct).get(p1.id)
    b = db.query(CrmProduct).get(p2.id)
    assert a.stock == 10 and b.stock == 5  # 库存原样保留（不扣减）


def test_single_product_order_backcompat(client, db):
    """老路径（product_id 单产品，无 products）不受影响，products 富化含主产品。"""
    _, token = make_user(client)
    cid = _mk_customer(client, token, "R11单品客")
    p = _mk_product(db, "R11单品", price=500)
    o = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": p.id, "quantity": 3},
        headers=auth_header(token),
    ).json()
    assert len(o["products"]) == 1
    assert o["products"][0]["product_id"] == p.id and o["products"][0]["quantity"] == 3
    assert float(o["amount_after"]) == 1500.0


def test_zero_stock_order_allowed(client, db):
    """R11：互联网产品不管理库存——0 库存标品可直接下单并支付（库存校验已退役）。"""
    _, token = make_user(client)
    cid = _mk_customer(client, token, "R11零库存客")
    p = _mk_product(db, "R11零库存品", stock=0)
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": p.id,
              "products": [{"product_id": p.id, "quantity": 2}]},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    r2 = client.post(f"/api/v1/orders/{resp.json()['id']}/pay", json={}, headers=auth_header(token))
    assert r2.status_code == 200


def test_contact_multi_customer(client, db):
    _, token = make_user(client)
    ca = _mk_customer(client, token, "R11主属客")
    cb = _mk_customer(client, token, "R11辅属客")
    resp = client.post(
        f"/api/v1/customers/{ca}/contacts",
        json={"name": "李多头", "extra_customer_ids": [cb]},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text

    # B 客户的 360 联系列表也能看到该联系人（辅助归属）
    r360 = client.get(f"/api/v1/customers/{cb}/360", headers=auth_header(token)).json()
    assert any(c["name"] == "李多头" for c in r360["contacts"])

    # 独立联系人页：多归属名富化
    rlist = client.get("/api/v1/contacts", headers=auth_header(token)).json()
    row = next(c for c in rlist["items"] if c["name"] == "李多头")
    assert str(ca) in (row.get("customer_names") or {}) and str(cb) in (row.get("customer_names") or {})


def test_contact_extra_validation(client, db):
    _, token = make_user(client)
    ca = _mk_customer(client, token, "R11校验客")
    # 含主归属自身 → 400
    r1 = client.post(
        f"/api/v1/customers/{ca}/contacts",
        json={"name": "王自环", "extra_customer_ids": [ca]},
        headers=auth_header(token),
    )
    assert r1.status_code == 400
    # 不存在的客户 → 404
    r2 = client.post(
        f"/api/v1/customers/{ca}/contacts",
        json={"name": "王虚空", "extra_customer_ids": [99999]},
        headers=auth_header(token),
    )
    assert r2.status_code == 404


# ---------- 跟进 沟通对象多选 ----------

def test_activity_multi_contacts(client, db):
    _, token = make_user(client)
    ca = _mk_customer(client, token, "R11跟进客")
    cb = _mk_customer(client, token, "R11跟进客B")
    c1 = client.post(f"/api/v1/customers/{ca}/contacts", json={"name": "赵一"}, headers=auth_header(token)).json()
    c2 = client.post(
        f"/api/v1/customers/{ca}/contacts",
        json={"name": "钱二", "extra_customer_ids": [cb]},
        headers=auth_header(token),
    ).json()
    resp = client.post(
        "/api/v1/activities",
        json={"method": "visit", "content": "多人会谈", "customer_id": ca,
              "contact_ids": [c1["id"], c2["id"]]},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    a = resp.json()
    assert a["contact_ids"] == [c1["id"], c2["id"]]
    assert a["contact_id"] == c1["id"]  # 主对象=首个
    assert a["contact_names"] == ["赵一", "钱二"]

    # 辅助归属联系人（钱二主属A）也能勾——上面已含；不属于该客户 → 400
    c3 = client.post(f"/api/v1/customers/{cb}/contacts", json={"name": "孙外"}, headers=auth_header(token)).json()
    r2 = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "x", "customer_id": ca, "contact_ids": [c3["id"]]},
        headers=auth_header(token),
    )
    assert r2.status_code == 400


# ---------- 商机 意向产品多选 + 转订单带出 ----------

def test_opportunity_product_ids_and_to_order(client, db):
    _, token = make_user(client)
    cid = _mk_customer(client, token, "R11商机客")
    p1 = _mk_product(db, "R11意向A", price=1000)
    p2 = _mk_product(db, "R11意向B", price=2000)
    opp = client.post(
        "/api/v1/opportunities",
        json={"name": "R11组合商机", "customer_id": cid, "amount": 3000, "product_ids": [p1.id, p2.id]},
        headers=auth_header(token),
    ).json()
    assert opp["product_ids"] == [p1.id, p2.id]
    assert opp["product_names"] == ["R11意向A", "R11意向B"]

    # 非法意向产品
    r404 = client.post(
        "/api/v1/opportunities",
        json={"name": "坏商机", "customer_id": cid, "product_ids": [99999]},
        headers=auth_header(token),
    )
    assert r404.status_code == 404

    # 赢单 → 转订单 prefill 带出意向产品
    client.post(f"/api/v1/opportunities/{opp['id']}/win", headers=auth_header(token))
    prefill = client.post(f"/api/v1/opportunities/{opp['id']}/to-order", json={"mode": "prefill"}, headers=auth_header(token)).json()
    assert prefill["product_ids"] == [p1.id, p2.id]

    # create 模式按明细建单
    created = client.post(
        f"/api/v1/opportunities/{opp['id']}/to-order",
        json={"mode": "create", "products": [
            {"product_id": p1.id, "quantity": 1}, {"product_id": p2.id, "quantity": 1},
        ], "amount_after": 3000},
        headers=auth_header(token),
    ).json()
    assert len(created["order"]["products"]) == 2
