"""订单用例（P2 验收第 3 条）。

R19：订单状态机（draft/pending_pay/paid/completed/cancelled）整体删除，
相关断言改为围绕 pay_status(unpaid/paid) 表达，并额外锁定"三个动作接口已下线"。
"""

from tests.conftest import auth_header, make_user
from tests.test_numbering import create_order_via_api, make_product, setup_customer


def setup_order(client, db, token):
    product = make_product(db)
    cid = setup_customer(client, token)
    order = create_order_via_api(client, token, product.id, cid).json()
    return order


def test_create_is_unpaid_with_number(client, db):
    """建单即「未收款」，编号仍由服务端生成；响应里不该再有 status 字段。"""
    _, token = make_user(client)
    order = setup_order(client, db, token)
    assert order["pay_status"] == "unpaid"
    assert order["order_no"].startswith("HTBZ")
    assert "status" not in order


def test_status_actions_are_gone(client, db):
    """R19：待支付 / 完成 / 取消 三个状态动作接口已下线，调用应为 404。"""
    _, token = make_user(client)
    order = setup_order(client, db, token)
    for action in ("pending-pay", "complete", "cancel"):
        resp = client.post(f"/api/v1/orders/{order['id']}/{action}", headers=auth_header(token))
        assert resp.status_code == 404, f"{action} 应已下线"


def test_pay_is_one_way_gate(client, db):
    """标记支付：一次性置为已收款，禁止重复操作。"""
    _, token = make_user(client)
    order = setup_order(client, db, token)
    resp = client.post(
        f"/api/v1/orders/{order['id']}/pay",
        json={},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["order"]["pay_status"] == "paid"
    assert "status" not in body["order"]
    # 重复支付 → 409
    resp = client.post(
        f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token)
    )
    assert resp.status_code == 409
    assert resp.json()["code"] == "STATE_CONFLICT"


def test_after_paid_only_remark_and_receipt_editable(client, db):
    """P2 验收 3：paid 后 PATCH 仅备注/协同人/收款金额可改。

    R18：发件人/收件人/备用地址/物流单号四个字段已整体删除（卖服务不发货），
    这里改成验还能改的那几项。
    """
    _, token = make_user(client)
    order = setup_order(client, db, token)
    client.post(f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token))

    # 改备注 / 补记收款 → 允许
    resp = client.patch(
        f"/api/v1/orders/{order['id']}",
        json={"remark": "加急", "received_amount": 1},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert resp.json()["remark"] == "加急"
    assert resp.json()["received_amount"] == 1

    # 改成交金额 → 409
    resp = client.patch(
        f"/api/v1/orders/{order['id']}", json={"amount_after": 1}, headers=auth_header(token)
    )
    assert resp.status_code == 409
    assert "支付后仅" in resp.json()["message"]

    # 改数量 → 409
    resp = client.patch(
        f"/api/v1/orders/{order['id']}", json={"quantity": 99}, headers=auth_header(token)
    )
    assert resp.status_code == 409

    # 物流字段已不存在：提交了也只是被 Pydantic 忽略，不会 500
    resp = client.patch(
        f"/api/v1/orders/{order['id']}", json={"tracking_no": "SF123"}, headers=auth_header(token)
    )
    assert resp.status_code == 200
    assert "tracking_no" not in resp.json()


def test_unpaid_order_amount_editable(client, db):
    """未收款前金额/数量可自由改（原 draft 可改语义，R19 改为看 pay_status）。"""
    _, token = make_user(client)
    order = setup_order(client, db, token)
    resp = client.patch(
        f"/api/v1/orders/{order['id']}",
        json={"amount_after": 888, "quantity": 2},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert float(resp.json()["amount_after"]) == 888
    assert resp.json()["quantity"] == 2


def test_list_filter_by_pay_status(client, db):
    """列表按收款状态过滤（原 status 查询参数已下线）。"""
    _, token = make_user(client)
    order = setup_order(client, db, token)
    resp = client.get("/api/v1/orders?pay_status=unpaid&page_size=100", headers=auth_header(token))
    assert resp.status_code == 200
    assert any(o["id"] == order["id"] for o in resp.json()["items"])

    client.post(f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token))
    resp = client.get("/api/v1/orders?pay_status=unpaid&page_size=100", headers=auth_header(token))
    assert all(o["id"] != order["id"] for o in resp.json()["items"])
