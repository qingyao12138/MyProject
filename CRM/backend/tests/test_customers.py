"""客户/联系人/360 用例。"""

from tests.conftest import auth_header, make_user


def test_customer_crud(client):
    _, token = make_user(client)
    resp = client.post(
        "/api/v1/customers",
        json={"name": "同鑫财税", "grade": "A", "industry": "finance"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["warning"] == []
    cid = body["item"]["id"]
    resp = client.patch(
        f"/api/v1/customers/{cid}", json={"grade": "B"}, headers=auth_header(token)
    )
    assert resp.json()["grade"] == "B"


def test_customer_duplicate_warning(client):
    _, token = make_user(client)
    client.post(
        "/api/v1/customers",
        json={"name": "同鑫", "phone": "13900000001"},
        headers=auth_header(token),
    )
    resp = client.post(
        "/api/v1/customers",
        json={"name": "同鑫分部", "phone": "13900000001"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert len(resp.json()["warning"]) == 1


def test_contact_crud_and_delete_guard(client):
    _, token = make_user(client)
    cid = client.post(
        "/api/v1/customers", json={"name": "同鑫"}, headers=auth_header(token)
    ).json()["item"]["id"]
    contact = client.post(
        f"/api/v1/customers/{cid}/contacts",
        json={"name": "王总", "role": "decision_maker", "is_primary": True},
        headers=auth_header(token),
    ).json()
    assert contact["is_primary"] is True
    # 黑盒 BUG-8：主联系人不可删
    resp = client.delete(
        f"/api/v1/customers/{cid}/contacts/{contact['id']}", headers=auth_header(token)
    )
    assert resp.status_code == 400
    # 普通联系人无关联 → 可删
    c2 = client.post(
        f"/api/v1/customers/{cid}/contacts", json={"name": "李四"}, headers=auth_header(token)
    ).json()
    resp = client.delete(f"/api/v1/customers/{cid}/contacts/{c2['id']}", headers=auth_header(token))
    assert resp.status_code == 200


def test_customer_360(client):
    _, token = make_user(client)
    cid = client.post(
        "/api/v1/customers", json={"name": "同鑫财税"}, headers=auth_header(token)
    ).json()["item"]["id"]
    client.post(
        f"/api/v1/customers/{cid}/contacts", json={"name": "王总"}, headers=auth_header(token)
    )
    opp = client.post(
        "/api/v1/opportunities",
        json={"name": "黄金版", "customer_id": cid, "amount": 20000},
        headers=auth_header(token),
    ).json()
    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "首次沟通", "customer_id": cid, "opportunity_id": opp["id"]},
        headers=auth_header(token),
    )
    resp = client.get(f"/api/v1/customers/{cid}/360", headers=auth_header(token))
    assert resp.status_code == 200
    body = resp.json()
    assert len(body["contacts"]) == 1
    assert len(body["opportunities"]) == 1
    assert len(body["activities"]) == 1
    assert body["stats"]["order_count"] == 0
