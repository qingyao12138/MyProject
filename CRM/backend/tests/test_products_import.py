"""产品库与 Excel 导入用例（P2 验收第 4 条）。"""


from app.models.sys import SysAuditLog
from tests.conftest import auth_header, make_user


def csv_bytes(lines: list[str]) -> tuple[bytes, str]:
    return "\n".join(lines).encode("utf-8-sig"), "products.csv"


def test_product_crud_permissions(client):
    _, sales_token = make_user(client, username="prod_sales", role="sales")
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    # R13 定稿：sales 不能写产品
    resp = client.post(
        "/api/v1/products",
        json={"name": "X", "code": "CPX"},
        headers=auth_header(sales_token),
    )
    assert resp.status_code in (403, 404)
    # admin 可以
    resp = client.post(
        "/api/v1/products",
        json={"name": "GEO黄金版", "code": "CP001", "sale_price": 23800, "cost_price": 5000, "stock": 10},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 200
    pid = resp.json()["id"]
    # 重复编号 → 409
    resp = client.post(
        "/api/v1/products",
        json={"name": "重复", "code": "CP001"},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 409
    # 更新
    resp = client.patch(
        f"/api/v1/products/{pid}", json={"stock": 99}, headers=auth_header(admin["access_token"])
    )
    assert resp.status_code == 200 and resp.json()["stock"] == 99



def test_lead_csv_import_preview_then_confirm(client):
    _, token = make_user(client)
    content = (
        "线索名称*,来源,电话,微信,公司/个人,备注\n"
        "线索甲,referral,13800011111,,公司,备注1\n"
        ",referral,,,,缺名称行\n"
        "线索乙,cold_call,13800012222,,个人,\n"
    ).encode("utf-8-sig")

    # 预览
    resp = client.post(
        "/api/v1/leads/import?confirm=false",
        files={"file": ("leads.csv", content, "text/csv")},
        headers=auth_header(token),
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["total"] == 3
    assert len(body["ok"]) == 2 and len(body["err"]) == 1
    assert "名称" in body["err"][0]["message"]

    # 确认入库
    resp = client.post(
        "/api/v1/leads/import?confirm=true",
        files={"file": ("leads.csv", content, "text/csv")},
        headers=auth_header(token),
    )
    assert resp.json()["imported"] == 2
    listed = client.get("/api/v1/leads", headers=auth_header(token)).json()
    assert listed["total"] == 2


def test_transfer_owner_with_related(client, db):
    """客户转移 owner（主管/管理员，R14 起限团队成员），连带机会/订单。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()["access_token"]
    m1 = client.post("/api/v1/users", json={"username": "m1", "password": "pass12345", "name": "主管M1", "role": "manager"},
                     headers=auth_header(admin)).json()
    # s1/s2 都挂在 m1 名下——主管的默认范围=团队成员，转移双方都得在团队里
    s1_user = client.post("/api/v1/users", json={"username": "s1", "password": "pass12345", "name": "销售S1",
                                                 "role": "manager", "manager_id": m1["id"]}, headers=auth_header(admin)).json()
    s2_user = client.post("/api/v1/users", json={"username": "s2", "password": "pass12345", "name": "销售S2",
                                                 "role": "manager", "manager_id": m1["id"]}, headers=auth_header(admin)).json()
    s1 = client.post("/api/v1/auth/login", json={"username": "s1", "password": "pass12345"}).json()["access_token"]
    manager = client.post("/api/v1/auth/login", json={"username": "m1", "password": "pass12345"}).json()["access_token"]

    cid = client.post(
        "/api/v1/customers", json={"name": "同鑫"}, headers=auth_header(s1)
    ).json()["item"]["id"]
    client.post(
        "/api/v1/opportunities",
        json={"name": "黄金版", "customer_id": cid, "amount": 10000},
        headers=auth_header(s1),
    ).json()

    resp = client.post(
        f"/api/v1/customers/{cid}/transfer",
        json={"new_owner_id": s2_user["id"], "with_related": True},
        headers=auth_header(manager),
    )
    assert resp.status_code == 200
    assert resp.json()["owner_id"] == s2_user["id"]

    # 机会已连带转移
    detail = client.get(
        f"/api/v1/customers/{cid}/360", headers=auth_header(s2_user["id"])
        if False else auth_header(manager),
    ).json()
    assert detail["opportunities"][0]["owner_id"] == s2_user["id"]

    # 审计留痕
    log = (
        db.query(SysAuditLog)
        .filter_by(table_name="crm_customers", record_id=cid, action="assign")
        .first()
    )
    assert log is not None
    assert log.changed["owner_id"]["new"] == s2_user["id"]

    # R14 定稿：主管写范围=团队成员，可转移下属的客户
    resp = client.post(
        f"/api/v1/customers/{cid}/transfer",
        json={"new_owner_id": s1_user["id"]},
        headers=auth_header(manager),
    )
    assert resp.status_code == 200

    # 跨团队：别的主管既看不到也转不动（R14 起主管默认不再全量）
    outsider = make_user(client, username="m2", role="manager")[1]
    resp = client.post(
        f"/api/v1/customers/{cid}/transfer",
        json={"new_owner_id": s1_user["id"]},
        headers=auth_header(outsider),
    )
    assert resp.status_code == 404
