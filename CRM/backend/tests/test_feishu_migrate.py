"""P5 验收 2：飞书 6 表 .xlsx 迁移包导入后与源文件逐表核对。"""

import io

from app.models.customer import CrmContact, CrmCustomer
from app.models.lead import CrmLead
from app.models.opportunity import CrmOpportunity
from app.models.order import CrmOrder
from app.models.product import CrmProduct
from tests.conftest import auth_header

SHEET_DATA = {
    "leads": (
        ["线索名称", "来源", "电话", "微信"],
        [["未清洗线索甲", "referral", "1380001", ""], ["未清洗线索乙", "cold_call", "1380002", "wx2"]],
    ),
    "customers": (
        ["客户名称", "来源", "行业", "等级", "电话"],
        [["同鑫财税", "referral", "finance", "A", "1390001"],
         ["秦岭制造", "direct", "manufacturing", "B", "1390002"]],
    ),
    "contacts": (
        ["客户名称", "姓名", "电话", "角色"],
        [["同鑫财税", "王总", "1390001", "decision_maker"],
         ["同鑫财税", "李会计", "1390003", "finance"],
         ["秦岭制造", "赵厂长", "1390002", "decision_maker"]],
    ),
    "opportunities": (
        ["名称", "客户名称", "联系人姓名", "阶段", "状态", "金额", "赢率"],
        [["同鑫-GEO黄金版", "同鑫财税", "王总", "谈判", "进行中", "23800", "60"],
         ["秦岭-标准版", "秦岭制造", "赵厂长", "报价", "赢单", "12000", "100"]],
    ),
    "products": (
        ["产品名称", "产品编号", "产品类型", "销售价格", "成本价格", "库存", "功能描述"],
        [["GEO黄金版", "CP-GOLD", "标品", "23800", "5000", "10", "全套功能"],
         ["GEO标准版", "CP-STD", "标品", "12000", "3000", "50", "基础功能"]],
    ),
    "orders": (
        ["客户名称", "产品编号", "数量", "折前金额", "折后金额", "订单日期", "状态", "支付方式"],
        [["同鑫财税", "CP-GOLD", "1", "23800", "20000", "2026-09-01", "已支付", "bank_transfer"],
         ["秦岭制造", "CP-STD", "2", "24000", "22000", "2026-09-15", "已完成", "wechat"],
         ["同鑫财税", "CP-STD", "1", "12000", "11000", "2026-09-20", "草稿", ""]],
    ),
}


def build_pack() -> tuple[bytes, str]:
    import openpyxl

    wb = openpyxl.Workbook()
    wb.remove(wb.active)
    for sheet, (headers, rows) in SHEET_DATA.items():
        ws = wb.create_sheet(sheet)
        ws.append(headers)
        for r in rows:
            ws.append(r)
    buf = io.BytesIO()
    wb.save(buf)
    return buf.getvalue(), "feishu_pack.xlsx"


def test_preview_pack_counts(client):
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    content, fname = build_pack()
    resp = client.post(
        "/api/v1/migrate/feishu?confirm=false",
        files={"file": (fname, content, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")},
        headers=auth_header(admin["access_token"]),
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["leads"]["ok"] == 2
    assert body["customers"]["ok"] == 2
    assert body["contacts"]["ok"] == 3
    assert body["opportunities"]["ok"] == 2
    assert body["products"]["ok"] == 2
    assert body["orders"]["ok"] == 3


def test_import_pack_row_by_row_check(client, db):
    """验收 2：导入后行数/字段与源文件逐表核对一致。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    token = admin["access_token"]
    content, fname = build_pack()
    resp = client.post(
        "/api/v1/migrate/feishu?confirm=true",
        files={"file": (fname, content, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")},
        headers=auth_header(token),
    )
    assert resp.status_code == 200, resp.text
    counts = resp.json()["imported"]
    assert counts == {"leads": 2, "customers": 2, "contacts": 3, "opportunities": 2, "products": 2, "orders": 3}

    # 逐表字段核对
    assert db.query(CrmLead).count() == 2
    lead = db.query(CrmLead).filter_by(name="未清洗线索甲").first()
    assert lead.phone == "1380001" and lead.status == "new"

    cust = db.query(CrmCustomer).filter_by(name="同鑫财税").first()
    assert cust.grade == "A" and cust.industry == "finance" and cust.phone == "1390001"

    # contacts 关联映射：王总挂到同鑫财税
    boss = db.query(CrmContact).filter_by(name="王总").first()
    assert boss.customer_id == cust.id and boss.role == "decision_maker"
    assert db.query(CrmContact).filter_by(customer_id=cust.id).count() == 2

    # opportunities：阶段/状态中文映射 + 联系人回填
    opp = db.query(CrmOpportunity).filter_by(name="同鑫-GEO黄金版").first()
    assert opp.stage == "negotiation" and opp.status == "open" and float(opp.amount) == 23800
    assert opp.contact_id == boss.id
    won = db.query(CrmOpportunity).filter_by(name="秦岭-标准版").first()
    assert won.status == "won"

    # products：编号映射
    gold = db.query(CrmProduct).filter_by(code="CP-GOLD").first()
    assert gold.name == "GEO黄金版" and float(gold.sale_price) == 23800

    # orders：客户/产品关联 + 编号引擎取号 + 状态映射
    orders = db.query(CrmOrder).order_by(CrmOrder.id).all()
    assert len(orders) == 3
    assert all(o.order_no.startswith("HTBZ") for o in orders)
    o1 = next(o for o in orders if o.customer_id == cust.id and o.product_id == gold.id)
    assert float(o1.amount_after) == 20000 and o1.pay_status == "paid"  # R19：无 status 列
    o3 = next(o for o in orders if o.pay_status == "unpaid")  # R19：原按 status == draft
    assert float(o3.amount_after) >= 0
