"""R10 Base 业务逻辑对齐用例（2026-10-09 复核文档 §3~§5）。

覆盖：双评分派生（progress/quality）、转商机闸门 R5、订单三口径（合同/收款/待收）、
交付 10 段阶段 + 提单/接单、客户/联系人画像标签字典校验。
"""

from tests.conftest import auth_header, make_user


def _mk_customer(client, token, name="R10客"):
    return client.post("/api/v1/customers", json={"name": name}, headers=auth_header(token)).json()["item"]["id"]


def _mk_activity(client, token, cid, **extra):
    payload = {"method": "phone", "content": "沟通", "customer_id": cid, **extra}
    resp = client.post("/api/v1/activities", json=payload, headers=auth_header(token))
    assert resp.status_code == 200, resp.text
    return resp.json()


# ---------- 双评分模型（Base 跟单质量公式） ----------

def test_quality_rule_counts(client):
    """R13：跟单质量手动填写（Base 公式已内置未启用）——手动值直接落库，闸门按手动 A 级判定。"""
    _, token = make_user(client)
    cid = _mk_customer(client, token)
    ratings_a4 = dict(rating_urgency="A", rating_funding="A", rating_decision="A",
                      rating_company="A", rating_product="B", rating_personal="B")
    a = _mk_activity(client, token, cid, **ratings_a4, quality="A")
    assert a["quality"] == "A" and a["gate_hit"] is True  # 手动 A 级即命中闸门

    b = _mk_activity(client, token, cid, **ratings_a4, quality="B")
    assert b["quality"] == "B" and b["gate_hit"] is False

    c = _mk_activity(client, token, cid, **ratings_a4, quality="C")
    assert c["quality"] == "C" and c["gate_hit"] is False


def test_quality_partial_or_empty(client):
    """R13：未手动填写时质量为空（派生已退役；六维仅作画像记录）。"""
    _, token = make_user(client)
    cid = _mk_customer(client, token)
    partial = _mk_activity(client, token, cid, rating_urgency="A", rating_funding="A",
                           rating_decision="A", rating_company="A")  # 缺两维
    assert partial["quality"] is None
    none_rated = _mk_activity(client, token, cid)
    assert none_rated["quality"] is None and none_rated["progress"] == 0


def test_progress_is_checklist_count(client):
    """跟单进度 = 勾选数（Base「跟单进度/20」字段计数）。"""
    _, token = make_user(client)
    cid = _mk_customer(client, token)
    act = _mk_activity(client, token, cid, checklist=["i1", "i2", "i3", "i5", "i9"])
    assert act["progress"] == 5


def test_checklist_invalid_item_rejected(client):
    _, token = make_user(client)
    cid = _mk_customer(client, token)
    resp = client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "x", "customer_id": cid, "checklist": ["i99"]},
        headers=auth_header(token),
    )
    assert resp.status_code == 400


# ---------- 转商机闸门 R5 ----------

def test_gate_derivation(client, db):
    """闸门派生标记仍计算（列保留）；R13 闸门提醒规则与通知已按用户要求移除。"""
    from app.models.automation import CrmNotification

    _, token = make_user(client)
    uid = client.get("/api/v1/auth/me", headers=auth_header(token)).json()["id"]
    cid = _mk_customer(client, token)

    # 条件①：勾到「设计方案」i15（即使质量不佳也命中）
    act = _mk_activity(client, token, cid, checklist=["i15"], rating_urgency="C",
                       rating_funding="C", rating_decision="C", rating_company="C",
                       rating_product="C", rating_personal="C")
    assert act["gate_hit"] is True and act["progress"] == 1

    notes = db.query(CrmNotification).filter(CrmNotification.user_id == uid).all()
    assert not any("单子来啦" in n.title for n in notes), "闸门提醒应已移除，不再发通知"

    # 条件③：进度 >12（勾 13 项）
    act2 = _mk_activity(client, token, cid, checklist=[f"i{i}" for i in range(1, 14)])
    assert act2["progress"] == 13 and act2["gate_hit"] is True

    # 不命中：少量勾选 + 全 C 质量
    act3 = _mk_activity(client, token, cid, checklist=["i1"], rating_urgency="C",
                        rating_funding="C", rating_decision="C", rating_company="C",
                        rating_product="C", rating_personal="C")
    assert act3["gate_hit"] is False


# ---------- 订单三口径（合同/收款/待收） ----------

def _mk_product(client, db):
    from tests.test_orders import make_product

    return make_product(db)


def test_order_three_amounts(client, db):
    """合同总额缺省=折后；待收=合同−收款；支付后收款联动补齐（Base 公式等价）。"""
    from tests.test_orders import setup_customer

    _, token = make_user(client)
    product = _mk_product(client, db)
    cid = setup_customer(client, token)
    resp = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "amount_after": 10000,
              "received_amount": 3000},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    o = resp.json()
    assert float(o["contract_amount"]) == 10000.0
    assert float(o["received_amount"]) == 3000.0
    assert float(o["receivable"]) == 7000.0

    # 分期补记收款（paid 前可改）
    resp2 = client.patch(
        f"/api/v1/orders/{o['id']}", json={"received_amount": 6000}, headers=auth_header(token)
    )
    assert resp2.status_code == 200 and float(resp2.json()["receivable"]) == 4000.0

    # 支付=全额收款：received 联动到合同额，待收归零
    resp3 = client.post(
        f"/api/v1/orders/{o['id']}/pay", json={},
        headers=auth_header(token),
    )
    assert resp3.status_code == 200, resp3.text
    paid = resp3.json()["order"]
    assert float(paid["received_amount"]) == 10000.0
    assert float(paid["receivable"]) == 0.0


# ---------- 交付 10 段阶段 + 提单/接单 ----------

def _mk_paid_order_with_delivery(client, db, token):
    """R14：自动交单规则已删——支付后手动转交付构造交付单（提单人=操作人语义不变）。"""
    from tests.test_orders import make_product, setup_customer

    product = make_product(db)
    cid = setup_customer(client, token)
    o = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "amount_after": 500},
        headers=auth_header(token),
    ).json()
    resp = client.post(
        f"/api/v1/orders/{o['id']}/pay", json={},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    d_resp = client.post(f"/api/v1/orders/{o['id']}/to-delivery", headers=auth_header(token)).json()
    delivery = client.get(f"/api/v1/deliveries/{d_resp['id']}", headers=auth_header(token)).json()
    return delivery, o


def test_delivery_stage_and_accept_flow(client, db):
    """自动交单带入提单人/提单日期；接单补 accepted_at；stage 10 段可推进、非法值拒绝。"""
    _, token = make_user(client)
    uid = client.get("/api/v1/auth/me", headers=auth_header(token)).json()["id"]
    delivery, order = _mk_paid_order_with_delivery(client, db, token)

    assert delivery["stage"] == "waiting" and delivery["stage_label"] == "等待分配"
    assert delivery["submitter_id"] == uid  # 提单人=订单创建人（Base 转交付预填语义）
    assert delivery["submit_at"] is not None

    # 接单：pending → delivering，补接单日期
    resp = client.patch(
        f"/api/v1/deliveries/{delivery['id']}",
        json={"status": "delivering", "stage": "starting"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    d = resp.json()
    assert d["accepted_at"] is not None
    assert d["stage"] == "starting" and d["stage_label"] == "启动工作"

    # stage 非法值拒绝
    resp2 = client.patch(
        f"/api/v1/deliveries/{delivery['id']}", json={"stage": "bad_stage"},
        headers=auth_header(token),
    )
    assert resp2.status_code in (400, 422)

    # 逐段推进到终态（不强制顺序）
    resp3 = client.patch(
        f"/api/v1/deliveries/{delivery['id']}", json={"stage": "after_sales"},
        headers=auth_header(token),
    )
    assert resp3.json()["stage_label"] == "售后维护"


# ---------- 客户/联系人画像标签 ----------

def test_customer_profile_and_base_fields(client):
    _, token = make_user(client)
    resp = client.post(
        "/api/v1/customers",
        json={"name": "画像客", "profile_tags": ["c1_1", "c5_3"],
              "main_business": "AI 营销服务", "target_group": "中小企业"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    item = resp.json()["item"]
    assert item["profile_tags"] == ["c1_1", "c5_3"]
    assert item["main_business"] == "AI 营销服务"

    # 非法标签码拒绝
    resp2 = client.post(
        "/api/v1/customers", json={"name": "画像客2", "profile_tags": ["c9_99"]},  # R13 九维后 c9_9 合法，改用不存在码
        headers=auth_header(token),
    )
    assert resp2.status_code == 400


def test_contact_profile_dept_and_role(client):
    _, token = make_user(client)
    cid = _mk_customer(client, token)
    resp = client.post(
        f"/api/v1/customers/{cid}/contacts",
        json={"name": "王决策", "role": "decision_maker", "dept": "gen_office",
              "profile_tags": ["t1_1", "t10_3"], "phone": "13900000002"},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    c = resp.json()
    assert c["dept"] == "gen_office"
    assert c["profile_tags"] == ["t1_1", "t10_3"]

    # 非法部门/标签拒绝
    resp2 = client.post(
        f"/api/v1/customers/{cid}/contacts",
        json={"name": "李经办", "dept": "no_such_dept"},
        headers=auth_header(token),
    )
    assert resp2.status_code == 400
    resp3 = client.post(
        f"/api/v1/customers/{cid}/contacts",
        json={"name": "李经办", "profile_tags": ["t99_1"]},
        headers=auth_header(token),
    )
    assert resp3.status_code == 400


# ---------- 字典选项全集（Base 对齐追加） ----------

def test_dict_seeds_extended(client, db):
    from app.services.dict_service import get_dict_map

    assert get_dict_map(db, "comm_checklist")["i15"] == "设计方案"
    assert get_dict_map(db, "customer_profile")["c4_1"] == "4.1重资产"  # R13 九维版
    assert len(get_dict_map(db, "contact_profile")) == 21
    assert len(get_dict_map(db, "comm_checklist")) == 18
    stages = get_dict_map(db, "delivery_stage")
    assert len(stages) == 10 and stages["waiting"] == "等待分配" and stages["after_sales"] == "售后维护"
    # 既有字典被追加而非覆盖
    src = get_dict_map(db, "customer_source")
    assert src["cold_call"] == "电话开发" and src["sea_pick"] == "公海挑选"
    ind = get_dict_map(db, "industry")
    assert ind["finance"] == "财税" and ind["gov_enterprise"] == "政事企服"
