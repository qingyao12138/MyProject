"""2026-10-08 黑盒测试报告整改回归用例。

覆盖：SEC-01/02/03 越权与鉴权顺序、LEAD-01/CUST-01 电话校验、
LEAD-02 线索查重、ORD-01 订单金额、PROD-01 价格倒挂、WB-03 临期口径。
"""


from tests.conftest import auth_header, make_user


def make_ops(client):
    return make_user(client, username="ops_bb3", role="ops", name="运营三号")[1]


# ---- SEC-01 / SEC-03：ops 越权写线索 + 先鉴权后参数校验 ----

def test_sec01_ops_cannot_create_lead(client):
    ops = make_ops(client)
    resp = client.post(
        "/api/v1/leads",
        json={"name": "交付越权线索", "source": "referral"},
        headers=auth_header(ops),
    )
    assert resp.status_code == 403
    assert "线索" in resp.json()["message"]


def test_sec03_auth_before_body_validation(client):
    """参数不全时也应先 403（先鉴权、后参数校验），而不是 422。"""
    ops = make_ops(client)
    resp = client.post("/api/v1/leads", json={}, headers=auth_header(ops))
    assert resp.status_code == 403
    resp = client.post("/api/v1/leads", headers=auth_header(ops))  # 无 body
    assert resp.status_code == 403


def test_sec01_ops_cannot_import_lead(client):
    import io

    ops = make_ops(client)
    csv = "线索名称*,来源,电话\n越权导入,referral,13800011111\n".encode("utf-8-sig")
    resp = client.post(
        "/api/v1/leads/import?confirm=true",
        files={"file": ("l.csv", io.BytesIO(csv), "text/csv")},
        headers=auth_header(ops),
    )
    assert resp.status_code == 403


# ---- SEC-02：ops 读线索/机会收敛为 403 ----

def test_sec02_ops_cannot_list_leads_or_opportunities(client):
    ops = make_ops(client)
    assert client.get("/api/v1/leads", headers=auth_header(ops)).status_code == 403
    assert client.get("/api/v1/opportunities", headers=auth_header(ops)).status_code == 403


def test_sec02_ops_customer360_still_works(client, db):
    """ops 自己的页面（客户 360/订单/交付）不受读收敛影响。"""
    ops = make_ops(client)

    # 造一个客户 + 360 聚合（manager 建，ops 只读查看）
    _, mgr = make_user(client, username="mgr_bb3", role="manager")
    cid = client.post(
        "/api/v1/customers", json={"name": "运营可读客户"}, headers=auth_header(mgr)
    ).json()["item"]["id"]
    resp = client.get(f"/api/v1/customers/{cid}/360", headers=auth_header(ops))
    assert resp.status_code == 200
    assert resp.json()["opportunities"] == []  # 机会区块对 ops 为空而非 500


# ---- LEAD-01 / CUST-01：电话格式校验（手工 4 入口 + CSV） ----

def test_lead_phone_format_rejected(client):
    _, token = make_user(client, username="s_phone1")
    for bad in ("abcde123", "123", "not-a-phone-@@"):
        resp = client.post(
            "/api/v1/leads",
            json={"name": f"电话校验{bad}", "phone": bad},
            headers=auth_header(token),
        )
        assert resp.status_code == 422, bad
        assert "电话" in resp.json()["message"]
    # 合法格式放行：手机 / 座机 / 400
    for ok in ("13800138000", "029-88888888", "400-800-8000"):
        resp = client.post(
            "/api/v1/leads",
            json={"name": f"电话合法{ok}", "phone": ok},
            headers=auth_header(token),
        )
        assert resp.status_code == 200, ok


def test_customer_and_contact_phone_format_rejected(client):
    _, token = make_user(client, username="s_phone2")
    resp = client.post(
        "/api/v1/customers", json={"name": "电话校验客户", "phone": "xyz-电话-99"},
        headers=auth_header(token),
    )
    assert resp.status_code == 422
    cid = client.post(
        "/api/v1/customers", json={"name": "正常客户"}, headers=auth_header(token)
    ).json()["item"]["id"]
    resp = client.post(
        f"/api/v1/customers/{cid}/contacts",
        json={"name": "王总", "phone": "12"},
        headers=auth_header(token),
    )
    assert resp.status_code == 422


def test_lead_csv_import_rejects_bad_phone(client):
    import io

    _, token = make_user(client, username="s_phone3")
    csv = (
        "线索名称*,来源,电话\n"
        "好电话,referral,13800011111\n"
        "坏电话,referral,abc999\n"
        "短号,referral,12\n"
    ).encode("utf-8-sig")
    resp = client.post(
        "/api/v1/leads/import?confirm=false",
        files={"file": ("l.csv", io.BytesIO(csv), "text/csv")},
        headers=auth_header(token),
    )
    body = resp.json()
    assert len(body["ok"]) == 1
    assert len(body["err"]) == 2
    assert all("电话" in e["message"] for e in body["err"])


# ---- LEAD-02：同名同电话线索查重 ----

def test_lead_duplicate_name_phone_blocked(client):
    _, token = make_user(client, username="s_dup")
    payload = {"name": "重复线索", "phone": "13800019999"}
    assert client.post("/api/v1/leads", json=payload, headers=auth_header(token)).status_code == 200
    resp = client.post("/api/v1/leads", json=payload, headers=auth_header(token))
    assert resp.status_code == 409
    assert "已存在" in resp.json()["message"]


# ---- ORD-01：折后金额必须大于 0 ----

def test_order_amount_after_must_be_positive(client, db):
    from tests.test_numbering import make_product, setup_customer

    _, token = make_user(client, username="s_ord1")
    product = make_product(db)
    cid = setup_customer(client, token)
    # 0 元：被「必须大于 0」校验拦截（黑盒 ORD-01）；负数：数值下限校验拦截
    resp = client.post(
        "/api/v1/orders",
        json={
            "customer_id": cid, "product_id": product.id,
            "amount_before": 100, "amount_after": 0,
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 422
    assert "大于 0" in resp.json()["message"]
    resp = client.post(
        "/api/v1/orders",
        json={
            "customer_id": cid, "product_id": product.id,
            "amount_before": 100, "amount_after": -1,
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 422


# ---- PROD-01：价格倒挂拦截 ----

def test_product_price_inversion_blocked(client):
    admin = client.post(
        "/api/v1/auth/login", json={"username": "admin", "password": "admin123"}
    ).json()
    resp = client.post(
        "/api/v1/products",
        json={"code": "BB3-INV-1", "name": "倒挂产品", "sale_price": 100, "cost_price": 500},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 422
    assert "成本价" in resp.json()["message"]
    # 部分更新同样拦截：先建正常产品，再把销售价改到成本价之下
    ok = client.post(
        "/api/v1/products",
        json={"code": "BB3-INV-2", "name": "正常产品", "sale_price": 600, "cost_price": 500},
        headers=auth_header(admin["access_token"]),
    ).json()
    resp = client.patch(
        f"/api/v1/products/{ok['id']}",
        json={"sale_price": 100},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 400
    assert "成本价" in resp.json()["message"]




# ---- 2026-10-08 第二轮黑盒（BUG-005/008/013/015/016） ----

def test_bug015_manager_users_list_only_sales(client):
    """BUG-015：主管拉用户清单仅返回销售，过滤管理员等账号。"""
    make_user(client, username="s_mgr_list", role="sales")
    _, mgr = make_user(client, username="mgr_list", role="manager")
    resp = client.get("/api/v1/users", headers=auth_header(mgr))
    assert resp.status_code == 200
    roles = {u["role"] for u in resp.json()}
    assert roles == {"sales"}  # 不再包含 admin/manager/ops

    admin = client.post(
        "/api/v1/auth/login", json={"username": "admin", "password": "admin123"}
    ).json()
    roles = {u["role"] for u in client.get(
        "/api/v1/users", headers=auth_header(admin["access_token"])).json()}
    assert "admin" in roles  # admin 仍见全量


def test_bug016_ops_audit_logs_forbidden(client):
    """BUG-016：交付/运营无审计菜单，读接口同样 403（前后端权限矩阵统一）。"""
    ops = make_user(client, username="ops_audit", role="ops")[1]
    resp = client.get("/api/v1/audit-logs", headers=auth_header(ops))
    assert resp.status_code == 403


def test_bug008_pay_without_method(client, db):
    """BUG-008 已随 R20 退役：标记支付不再需要支付方式，只记收款事实。"""
    from tests.test_numbering import make_product, setup_customer

    _, token = make_user(client, username="s_pay8")
    product = make_product(db)
    cid = setup_customer(client, token)
    order = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id,
              "amount_before": 100, "amount_after": 100},
        headers=auth_header(token),
    ).json()
    resp = client.post(
        f"/api/v1/orders/{order['id']}/pay", json={}, headers=auth_header(token)
    )
    assert resp.status_code == 200
    body = resp.json()["order"]
    assert body["pay_status"] == "paid"
    assert "pay_method" not in body  # R20：字段已下线，响应不再返回


def test_bug005_order_carries_customer_and_product_names(client, db):
    """BUG-005：订单列表/详情带出客户名与产品名。"""
    from tests.test_numbering import make_product, setup_customer

    _, token = make_user(client, username="s_ord5")
    product = make_product(db)
    cid = setup_customer(client, token)
    order = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id,
              "amount_before": 100, "amount_after": 100},
        headers=auth_header(token),
    ).json()
    assert order["customer_name"] == "同鑫财税"
    assert order["product_name"] == "GEO黄金版"
    listed = client.get("/api/v1/orders", headers=auth_header(token)).json()["items"]
    assert listed and listed[0]["customer_name"] and listed[0]["product_name"]


def test_bug013_dict_value_must_be_english_code(client):
    """BUG-013：字典存储值只允许小写英文码。"""
    admin = client.post(
        "/api/v1/auth/login", json={"username": "admin", "password": "admin123"}
    ).json()
    resp = client.post(
        "/api/v1/dicts",
        json={"dict_type": "lead_source", "value": "中文码测试", "label": "中文码"},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 422
    assert "英文" in resp.json()["message"] or "格式" in resp.json()["message"]


def test_bug011_schedule_carries_customer_name(client, db):
    """BUG-011：跟进日程带客户名。"""
    from tests.test_numbering import setup_customer

    _, token = make_user(client, username="s_sch11")
    cid = setup_customer(client, token)
    client.post(
        "/api/v1/activities",
        json={"method": "phone", "content": "bug011 跟进", "customer_id": cid,
              "next_at": "2026-10-08T23:00:00"},
        headers=auth_header(token),
    )
    body = client.get("/api/v1/activities/schedule", headers=auth_header(token)).json()
    names = [a.get("customer_name") for g in ("overdue", "today", "this_week")
             for a in body[g]]
    assert "同鑫财税" in names


# ---- 2026-10-08 第四轮黑盒（R4 BUG-1） ----

def test_r4_bug1_to_order_amount_inversion_returns_400(client, db):
    """R4 BUG-1：转订单折后>折前须返回 4xx 业务错误而非 500。"""
    from tests.test_numbering import make_product, setup_customer

    _, token = make_user(client, username="s_r4")
    product = make_product(db)
    cid = setup_customer(client, token)
    opp = client.post(
        "/api/v1/opportunities",
        json={"name": "R4倒挂机会", "customer_id": cid, "amount": 23800},
        headers=auth_header(token),
    ).json()
    client.post(f"/api/v1/opportunities/{opp['id']}/win", headers=auth_header(token))
    resp = client.post(
        f"/api/v1/opportunities/{opp['id']}/to-order",
        json={"mode": "create", "product_id": product.id,
              "amount_before": 23800, "amount_after": 28000},
        headers=auth_header(token),
    )
    assert resp.status_code == 400
    assert "折后" in resp.json()["message"]


# ---- 2026-10-08 第五轮黑盒（线上环境 R5） ----

def test_r5_bugF_convert_creates_opportunity(client):
    """R5 缺陷F：转化向导 create_opportunity=True 必须生成机会。"""
    _, token = make_user(client, username="s_r5f")
    lead = client.post(
        "/api/v1/leads",
        json={"name": "R5转化机会线索", "phone": "13800015555"},
        headers=auth_header(token),
    ).json()
    resp = client.post(
        f"/api/v1/leads/{lead['id']}/convert",
        json={
            "customer": {"name": "R5转化客户F"},
            "contact": {"name": "R5联系人"},
            "create_opportunity": True,
            "opportunity_name": "R5代账服务首单",
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["opportunity_id"] is not None  # 机会已生成
    opp = client.get(f"/api/v1/opportunities/{body['opportunity_id']}", headers=auth_header(token)).json()
    assert opp["name"] == "R5代账服务首单" and opp["status"] == "open"


def test_r5_bugAB_activity_next_at_feeds_schedule(client):
    """R5 缺陷A/B：带 next_at 的跟进必须进入工作台/日程统计。"""
    from tests.test_numbering import setup_customer

    _, token = make_user(client, username="s_r5ab")
    cid = setup_customer(client, token)
    resp = client.post(
        "/api/v1/activities",
        json={
            "method": "phone", "content": "R5 下次跟进联动验证",
            "customer_id": cid, "next_at": "2026-10-08 23:00:00",
        },
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    schedule = client.get("/api/v1/activities/schedule", headers=auth_header(token)).json()
    assert any(a["customer_name"] for g in ("overdue", "today", "this_week") for a in schedule[g]), \
        "next_at 已设置但日程无记录"


# ---- 线上需求(2026-10-09):删除账号(仅无数据可删) + 用户名格式 ----

def test_user_delete_requires_no_business_data(client, db):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    ah = auth_header(admin["access_token"])
    uid = client.post("/api/v1/users", json={"username": "del1", "password": "Passw0rd!x", "name": "待删", "role": "manager"}, headers=ah).json()["id"]

    # 名下有客户 → 拒绝并列出统计
    cid = client.post("/api/v1/customers", json={"name": "删除阻塞客户"}, headers=auth_header(
        client.post("/api/v1/auth/login", json={"username": "del1", "password": "Passw0rd!x"}).json()["access_token"]
    )).json()["item"]["id"]
    resp = client.delete(f"/api/v1/users/{uid}", headers=ah)
    assert resp.status_code == 400 and "客户" in resp.json()["message"]

    # 清掉客户后 → 可删
    from app.models.customer import CrmCustomer
    from app.db.session import SessionLocal  # noqa: F401 — 用 fixture db 直接删
    db.query(CrmCustomer).filter(CrmCustomer.id == cid).delete()
    db.commit()
    resp = client.delete(f"/api/v1/users/{uid}", headers=ah)
    assert resp.status_code == 200
    names = [u["username"] for u in client.get("/api/v1/users", headers=ah).json()]
    assert "del1" not in names


def test_user_delete_guards(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    ah = auth_header(admin["access_token"])
    # 不能删自己 / admin 角色不可删 / 非 admin 403
    assert client.delete("/api/v1/users/1", headers=ah).status_code == 400
    _, sales_tok = make_user(client, username="delguard")
    assert client.delete("/api/v1/users/2", headers=auth_header(sales_tok)).status_code in (400, 403)


def test_username_format_validated(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    ah = auth_header(admin["access_token"])
    resp = client.post("/api/v1/users", json={"username": "  ", "password": "Passw0rd!x", "name": "空格", "role": "sales"}, headers=ah)
    assert resp.status_code == 422
    resp = client.post("/api/v1/users", json={"username": "1abc", "password": "Passw0rd!x", "name": "数字开头", "role": "sales"}, headers=ah)
    assert resp.status_code == 422
