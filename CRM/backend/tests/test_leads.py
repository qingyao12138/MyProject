"""线索与转化用例。"""

from tests.conftest import auth_header, make_user


def create_lead(client, token, name="测试线索", phone="13900000001", **kw):
    resp = client.post(
        "/api/v1/leads",
        json={"name": name, "phone": phone, "source": "referral", **kw},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    return resp.json()


def test_lead_create_and_list(client):
    user, token = make_user(client)
    lead = create_lead(client, token)
    assert lead["status"] == "new" and lead["owner_id"] == user["id"]
    resp = client.get("/api/v1/leads", headers=auth_header(token))
    assert resp.status_code == 200
    assert resp.json()["total"] == 1


def test_lead_update(client):
    _, token = make_user(client)
    lead = create_lead(client, token)
    resp = client.patch(
        f"/api/v1/leads/{lead['id']}",
        json={"status": "working", "remark": "已电话沟通"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert resp.json()["status"] == "working"


def test_lead_assign_by_manager(client):
    make_user(client, username="s1", role="manager")
    user2, token2 = make_user(client, username="s2", role="manager")
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    lead = create_lead(client, token2)
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/assign",
        json={"owner_id": user2["id"]},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 200
    assert resp.json()["owner_id"] == user2["id"]


def test_lead_invalidate(client):
    _, token = make_user(client)
    lead = create_lead(client, token)
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/invalidate",
        json={"reason": "空号"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert resp.json()["status"] == "invalid"
    # 终态不可再改（R14：查看=总开关，无效线索对开启查看的人可见 → 走 409 状态冲突）
    resp = client.patch(
        f"/api/v1/leads/{lead['id']}", json={"remark": "x"}, headers=auth_header(token)
    )
    assert resp.status_code == 409


def test_convert_creates_customer_and_contact(client):
    _, token = make_user(client)
    lead = create_lead(client, token)
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={
            "customer": {"name": "陕西同鑫财税", "grade": "B", "industry": "finance"},
            "contact": {"name": "王总", "phone": "13900000001", "role": "decision_maker", "is_primary": True},
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["customer_id"] and body["contact_id"]
    assert body["lead"]["status"] == "converted"
    assert body["lead"]["converted_customer_id"] == body["customer_id"]
    # 二次转化被拒（R11：转化后线索从池中消失，非 admin 直接 404）
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={"customer": {"name": "x"}},
        headers=auth_header(token),
    )
    assert resp.status_code in (404, 409)


def test_convert_with_opportunity_details(client):
    """R15：转化时同步建机会，机会明细字段（金额/产品/优先程度/赢率/预计成交日）需落库。"""
    _, token = make_user(client)
    lead = create_lead(client, token)
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={
            "customer": {"name": "带机会的客户", "grade": "A", "industry": "tech", "source": "referral",
                         "main_business": "x", "target_group": "y", "address": "z", "profile_tags": ["c1_1"]},
            "contact": {"name": "李总", "phone": "13900000009"},
            "create_opportunity": True,
            "amount": 8800,
            "product_ids": [1, 2],
            "priority": "high",
            "win_rate": 60,
            "expected_date": "2026-12-01",
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["opportunity_id"], "应创建机会"
    opp = client.get(f"/api/v1/opportunities/{body['opportunity_id']}", headers=auth_header(token)).json()
    assert opp["amount"] == 8800
    assert opp["product_ids"] == [1, 2]
    assert opp["priority"] == "high"
    assert opp["win_rate"] == 60
    assert str(opp["expected_date"])[:10] == "2026-12-01"


def test_convert_preview_finds_duplicates(client):
    _, token = make_user(client)
    create_lead(client, token, phone="13911112222")
    resp = client.post(
        "/api/v1/leads",
        json={"name": "另一条", "phone": "13911112222"},
        headers=auth_header(token),
    )
    lead2 = resp.json()
    # 先转化第一条
    leads = client.get("/api/v1/leads", headers=auth_header(token)).json()["items"]
    first = next(l for l in leads if l["id"] != lead2["id"])
    client.post(
        f"/api/v1/leads/{first['id']}/convert",
        json={"customer": {"name": "同鑫财税"}},
        headers=auth_header(token),
    )
    # preview 应命中既有客户
    resp = client.get(f"/api/v1/leads/{lead2['id']}/convert-preview", headers=auth_header(token))
    assert resp.status_code == 200
    preview = resp.json()
    assert preview["suggestion"] == "merge"
    assert len(preview["matches"]) >= 1


def test_convert_merge_into_existing(client):
    _, token = make_user(client)
    lead = create_lead(client, token, phone="13933334444")
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={"customer": {"name": "老客户"}},
        headers=auth_header(token),
    )
    old_customer_id = resp.json()["customer_id"]

    lead2 = create_lead(client, token, name="复购线索", phone="13933334444")
    resp = client.post(
        f"/api/v1/leads/{lead2['id']}/convert",
        json={"customer": {"name": "ignored"}, "merge_into_customer_id": old_customer_id},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    assert resp.json()["customer_id"] == old_customer_id


def test_convert_ownership_and_visibility(client, db):
    """R11 定稿：转化即归属；转化后从池中消失（仅 admin 可见被谁转化）。"""
    from tests.conftest import make_user, auth_header as ah

    s1, t1 = make_user(client, username="cv1", role="sales")
    s2, t2 = make_user(client, username="cv2", role="sales")
    # R13：sales 无 leads.create → 由 admin 建线索，s2 转化（sales 有 convert 权限）
    admin_t = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()["access_token"]
    lead = client.post("/api/v1/leads", json={"name": "转化归属测试"}, headers=ah(admin_t)).json()

    # s2（非录入人）直接转化：客户归属 s2，线索 owner=转化人
    r = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={"customer": {"name": "转化归属客户A", "grade": "B", "industry": "finance", "source": "referral",
                            "main_business": "测试", "target_group": "测试", "address": "测试地址",
                            "profile_tags": ["c1_1"]}},
        headers=ah(t2),
    )
    assert r.status_code == 200, r.text
    assert r.json()["lead"]["status"] == "converted"
    assert r.json()["lead"]["owner_id"] == s2["id"]

    # R13 新语义：转化者（s2）能看到自己的转化记录；非转化者（s1）看不到
    lst_s1 = client.get("/api/v1/leads", headers=ah(t1)).json()
    assert all(x["id"] != lead["id"] for x in lst_s1["items"])  # s1 看不到
    lst_s2 = client.get("/api/v1/leads", headers=ah(t2)).json()
    assert any(x["id"] == lead["id"] for x in lst_s2["items"])  # s2 能看到（转化者）
    # admin 可见
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()["access_token"]
    lst2 = client.get("/api/v1/leads", headers=ah(admin)).json()
    row = next(x for x in lst2["items"] if x["id"] == lead["id"])
    assert row["status"] == "converted" and row["owner_id"] == s2["id"]


def test_recycle_unfollowed_leads(client, db):
    """R11：转化后 7 天无跟进 → 线索自动退回池并标注。"""
    from datetime import date, datetime, timedelta

    from app.models.lead import CrmLead
    from app.services.lead_service import recycle_unfollowed_leads
    from tests.conftest import make_user, auth_header as ah

    _, t1 = make_user(client, username="rc1", role="sales")
    # R13：sales 无 leads.create → admin 建线索
    admin_t = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()["access_token"]
    lead = client.post("/api/v1/leads", json={"name": "回收测试线索"}, headers=ah(admin_t)).json()
    client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={"customer": {"name": "回收测试客户B", "grade": "C", "industry": "finance", "source": "referral",
                            "main_business": "测试", "target_group": "测试", "address": "测试地址",
                            "profile_tags": ["c1_1"]}},
        headers=ah(t1),
    )
    # 模拟转化发生在 8 天前（updated_at 回拨）
    db.query(CrmLead).filter(CrmLead.id == lead["id"]).update(
        {"updated_at": datetime.now() - timedelta(days=8)}
    )
    db.commit()

    n = recycle_unfollowed_leads(db, today=date.today())
    assert n == 1
    db.expire_all()
    row = db.query(CrmLead).get(lead["id"])
    assert row.status == "new"
    assert row.converted_customer_id is None
    assert row.remark.startswith("【系统回收】")
