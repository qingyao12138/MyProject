"""机会状态机与看板用例（P1 验收第 3 条）。"""

from tests.conftest import auth_header, make_user


def setup_customer_opp(client, token, name="同鑫-GEO黄金版"):
    customer = client.post(
        "/api/v1/customers",
        json={"name": "陕西同鑫财税", "grade": "B"},
        headers=auth_header(token),
    ).json()["item"]
    opp = client.post(
        "/api/v1/opportunities",
        json={"name": name, "customer_id": customer["id"], "amount": 23800, "stage": "initial_visit"},
        headers=auth_header(token),
    ).json()
    return customer, opp


def test_opp_create(client):
    _, token = make_user(client)
    _, opp = setup_customer_opp(client, token)
    assert opp["status"] == "open"
    assert float(opp["amount"]) == 23800


def test_opp_stage_update_only_when_open(client):
    _, token = make_user(client)
    _, opp = setup_customer_opp(client, token)
    resp = client.patch(
        f"/api/v1/opportunities/{opp['id']}",
        json={"stage": "negotiation", "win_rate": 60},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert resp.json()["stage"] == "negotiation"


def test_win_is_terminal(client):
    _, token = make_user(client)
    _, opp = setup_customer_opp(client, token)
    resp = client.post(f"/api/v1/opportunities/{opp['id']}/win", headers=auth_header(token))
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "won" and body["won_at"]
    # won 后不可再改 stage（409）
    resp = client.patch(
        f"/api/v1/opportunities/{opp['id']}", json={"stage": "quote"}, headers=auth_header(token)
    )
    assert resp.status_code == 409
    assert resp.json()["code"] == "STATE_CONFLICT"
    # 也不可重复 win
    resp = client.post(f"/api/v1/opportunities/{opp['id']}/win", headers=auth_header(token))
    assert resp.status_code == 409


def test_lose_requires_reason(client):
    _, token = make_user(client)
    _, opp = setup_customer_opp(client, token)
    # 缺 lost_reason → 422（pydantic 校验）
    resp = client.post(f"/api/v1/opportunities/{opp['id']}/lose", json={}, headers=auth_header(token))
    assert resp.status_code == 422
    resp = client.post(
        f"/api/v1/opportunities/{opp['id']}/lose",
        json={"lost_reason": "预算砍掉"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "lost" and body["lost_reason"] == "预算砍掉"
    # lost 为终态
    resp = client.post(
        f"/api/v1/opportunities/{opp['id']}/lose",
        json={"lost_reason": "x"},
        headers=auth_header(token),
    )
    assert resp.status_code == 409


def test_kanban_groups_by_stage(client):
    _, token = make_user(client)
    _, opp = setup_customer_opp(client, token)
    client.patch(
        f"/api/v1/opportunities/{opp['id']}", json={"stage": "quote"}, headers=auth_header(token)
    )
    resp = client.get("/api/v1/opportunities/kanban", headers=auth_header(token))
    assert resp.status_code == 200
    body = resp.json()
    assert len(body["columns"]) == 4
    quote_col = next(c for c in body["columns"] if c["stage"] == "quote")
    assert quote_col["count"] == 1
    assert body["summary"]["total"] == 1
