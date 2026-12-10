"""自动化验收用例（R14 定稿：仅两条内置规则，规则增删走代码/seeds）。"""

from datetime import datetime, timedelta

from app.models.automation import CrmAutomationRule, CrmNotification
from app.models.customer import CrmCustomer
from app.automation.scheduler import run_no_followup_rules
from tests.conftest import auth_header, make_user
from tests.test_numbering import make_product


def setup_order(client, db, token, customer_name="auto-customer"):
    """建产品+客户+订单，返回 (order_dict, token)。"""
    product = make_product(db)
    cid = client.post(
        "/api/v1/customers", json={"name": customer_name}, headers=auth_header(token)
    ).json()["item"]["id"]
    order = client.post(
        "/api/v1/orders",
        json={"customer_id": cid, "product_id": product.id, "quantity": 2,
              "amount_before": 200, "amount_after": 180},
        headers=auth_header(token),
    ).json()
    return order, token


def pay(client, token, order_id, expect=200):
    return client.post(
        f"/api/v1/orders/{order_id}/pay", json={},
        headers=auth_header(token),
    )


def admin_header(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    return auth_header(admin["access_token"])


# ---- 规则清单（R14 定稿：仅两条） ----

def test_seeded_builtin_rules(db):
    """种子只注入两条内置规则（客户超时未跟进提醒 / 权限变更提醒）。"""
    rules = db.query(CrmAutomationRule).filter_by(is_builtin=True).all()
    names = {r.name for r in rules}
    assert names == {"客户超时未跟进提醒", "权限变更提醒"}
    assert all(r.is_active for r in rules)


def test_rule_crud_endpoints_removed(client, db):
    """规则增删改接口已随前端建造器移除；启停开关保留。"""
    ah = admin_header(client)
    assert client.post("/api/v1/automation/rules", json={"name": "x"}, headers=ah).status_code in (404, 405)
    assert client.patch("/api/v1/automation/rules/1", json={"name": "x"}, headers=ah).status_code in (404, 405)
    assert client.delete("/api/v1/automation/rules/1", headers=ah).status_code in (404, 405)
    rule = db.query(CrmAutomationRule).filter_by(name="权限变更提醒").first()
    resp = client.patch(f"/api/v1/automation/rules/{rule.id}/toggle?is_active=false", headers=ah)
    assert resp.status_code == 200 and resp.json()["is_active"] is False
    client.patch(f"/api/v1/automation/rules/{rule.id}/toggle?is_active=true", headers=ah)  # 还原


# ---- 规则：客户超时未跟进提醒 ----

def test_no_followup_notify_owner_and_manager(client, db):
    """客户超 7 天无跟进 → 通知归属销售 + 分管主管。"""
    mgr, _ = make_user(client, username="nf_mgr", role="manager")
    sales, _ = make_user(client, username="nf_sales", role="sales")
    uid, mgr_id = sales["id"], mgr["id"]
    from app.models.sys import SysUser

    db.query(SysUser).filter(SysUser.id == uid).update({"manager_id": mgr_id})
    # 直接入库一个 9 天前创建、无跟进的客户（归属销售）
    cust = CrmCustomer(name="超时未跟进客户", source="direct", industry="service", owner_id=uid,
                       created_by=uid, status="active",
                       created_at=datetime.now() - timedelta(days=9))
    db.add(cust)
    db.commit()

    runs = run_no_followup_rules(db)
    assert any(r.get("status") == "success" for r in runs), runs
    notes = db.query(CrmNotification).filter(CrmNotification.ntype == "customer_stale").all()
    assert notes and any("超时未跟进客户" in n.title for n in notes)
    assert {n.user_id for n in notes} == {uid, mgr_id}  # 销售 + 主管


def test_no_followup_idempotent_same_week(client, db):
    """同一静默周只提醒一次（次日扫描幂等跳过）。"""
    sales, _ = make_user(client, username="nf_idem", role="sales")
    db.add(CrmCustomer(name="幂等客户", source="direct", industry="service", owner_id=sales["id"],
                       created_by=sales["id"], status="active", created_at=datetime.now() - timedelta(days=8)))
    db.commit()
    r1 = run_no_followup_rules(db)
    r2 = run_no_followup_rules(db)
    assert any(r.get("status") == "success" for r in r1)
    assert all(r.get("status") != "success" for r in r2)  # 第二次全部幂等跳过


# ---- 规则：权限变更提醒 ----

def test_permission_change_notify_target_user(client, db):
    """管理员开通/关闭权限 → 当事用户收到含明细的通知；同秒双向不互吞。"""
    target, _ = make_user(client, username="pc_user", role="sales")
    uid = target["id"]
    ah = admin_header(client)

    def put_perms(perms):
        return client.put(f"/api/v1/users/{uid}/permissions",
                          json={"permissions": perms}, headers=ah)

    base = client.get(f"/api/v1/users/{uid}/permissions", headers=ah).json()["permissions"]
    # 开通（customers.transfer 销售默认 none；同秒内再关闭，验证幂等键不互吞）
    opened = dict(base, **{"customers.transfer": "all"})
    assert put_perms(opened).status_code == 200
    closed = dict(base, **{"customers.transfer": "none"})
    assert put_perms(closed).status_code == 200

    db.expire_all()  # API 在另一连接提交，刷新本会话快照
    notes = db.query(CrmNotification).filter(
        CrmNotification.user_id == uid, CrmNotification.ntype == "permission_change"
    ).order_by(CrmNotification.id.desc()).limit(2).all()
    assert len(notes) >= 2
    assert notes[1].body == "给你开通了「客户」的转移权限。", notes[1].body
    assert notes[0].body == "收回了你「客户」的转移权限。", notes[0].body


# ---- 支付不再自动交单（回归护栏） ----

def test_pay_no_longer_auto_creates_delivery(client, db):
    """自动交单规则已删：支付后不再自动生成交付单，手动转交付可用。"""
    _, token = make_user(client)  # 默认 manager
    order, token = setup_order(client, db, token)
    body = pay(client, token, order["id"]).json()
    assert body["delivery"] is None

    resp = client.post(f"/api/v1/orders/{order['id']}/to-delivery", headers=auth_header(token))
    assert resp.status_code == 200 and resp.json()["delivery_no"].startswith("JF")
    d = resp.json()
    # 手动交付可正常推进状态机
    client.patch(f"/api/v1/deliveries/{d['id']}", json={"deliver_date": "2026-10-20"}, headers=auth_header(token))
    assert client.patch(f"/api/v1/deliveries/{d['id']}", json={"status": "delivering"},
                        headers=auth_header(token)).status_code == 200
    assert client.patch(f"/api/v1/deliveries/{d['id']}", json={"status": "delivered"},
                        headers=auth_header(token)).status_code == 200
