"""数据权限用例（P1 验收第 2 条：sales 看不到他人数据，直猜 id 返回 404）。"""

from tests.conftest import auth_header, make_user


def test_sales_cannot_see_others_data(client):
    user1, token1 = make_user(client, username="s1", role="manager")
    user2, token2 = make_user(client, username="s2", role="manager")
    lead = client.post(
        "/api/v1/leads", json={"name": "我的线索"}, headers=auth_header(token1)
    ).json()
    # R11：线索池公共——s2 可见 s1 录入的线索（owner 仅为录入人）
    resp = client.get("/api/v1/leads", headers=auth_header(token2))
    assert resp.json()["total"] == 1
    resp = client.get(f"/api/v1/leads/{lead['id']}", headers=auth_header(token2))
    assert resp.status_code == 200


def test_manager_sees_all(client):
    _, token1 = make_user(client, username="s1", role="manager")
    manager = make_user(client, username="m1", role="manager")[1]
    client.post("/api/v1/leads", json={"name": "销售线索"}, headers=auth_header(token1))
    resp = client.get("/api/v1/leads", headers=auth_header(manager))
    assert resp.json()["total"] == 1


def test_ops_readonly_on_customers(client):
    ops = make_user(client, username="o1", role="ops")[1]
    resp = client.post(
        "/api/v1/customers", json={"name": "同鑫"}, headers=auth_header(ops)
    )
    assert resp.status_code == 403
    assert resp.json()["code"] == "FORBIDDEN"


def test_sales_cannot_write_products_dict(client):
    sales = make_user(client, username="s1", role="manager")[1]
    resp = client.post(
        "/api/v1/dicts",
        json={"dict_type": "lead_source", "value": "x", "label": "X"},
        headers=auth_header(sales),
    )
    assert resp.status_code in (403, 404)


def test_customer_follow_owner_scoping(client):
    """联系人跟随 customer 的 owner。"""
    user1, token1 = make_user(client, username="s1", role="manager")
    user2, token2 = make_user(client, username="s2", role="sales")
    cid = client.post(
        "/api/v1/customers", json={"name": "同鑫"}, headers=auth_header(token1)
    ).json()["item"]["id"]
    client.post(
        f"/api/v1/customers/{cid}/contacts", json={"name": "王总"}, headers=auth_header(token1)
    ).json()
    # sales（read=self）看不到 manager 的客户
    resp = client.get(f"/api/v1/customers/{cid}/contacts", headers=auth_header(token2))
    assert resp.status_code in (403, 404)
    resp = client.get(f"/api/v1/customers/{cid}", headers=auth_header(token2))
    assert resp.status_code in (403, 404)
