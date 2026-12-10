"""飞书 6 表全量迁移（P5 验收 2 / 02 §7）。

迁移包 = 一个多 sheet .xlsx，sheet 名固定：
    leads / customers / contacts / opportunities / products / orders
关联映射：
    contacts.customer_name → customers.name（建 customer_id 回填）
    opportunities.customer_name / contact_name → 对应 id
    orders.customer_name / product_code → 对应 id
用法（导入侧）：POST /migrate/feishu（confirm=false 预览，true 入库）
"""

from datetime import date, datetime

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError
from app.models.customer import CrmContact, CrmCustomer
from app.models.lead import CrmLead
from app.models.opportunity import CrmOpportunity
from app.models.order import CrmOrder
from app.models.product import CrmProduct
from app.models.sys import SysUser

SHEETS = ["leads", "customers", "contacts", "opportunities", "products", "orders"]


def _read_sheets(content: bytes) -> dict[str, list[dict]]:
    """读多 sheet xlsx → {sheet_name: [{列: 值}]}。"""
    try:
        import openpyxl
    except ImportError:
        raise BadRequestError("服务端未安装 openpyxl，请先 pip install openpyxl")
    wb = openpyxl.load_workbook(__import__("io").BytesIO(content), read_only=True, data_only=True)
    out: dict[str, list[dict]] = {}
    for name in wb.sheetnames:
        rows = list(wb[name].iter_rows(values_only=True))
        if not rows:
            out[name] = []
            continue
        headers = [str(h).strip() if h is not None else "" for h in rows[0]]
        out[name] = [dict(zip(headers, r)) for r in rows[1:] if any(v is not None for v in r)]
    return out


def _cell(row: dict, *names: str) -> str:
    for n in names:
        v = row.get(n)
        if v is not None and str(v).strip() != "":
            return str(v).strip()
    return ""


def _to_date(v) -> date | None:
    if v is None or str(v).strip() == "":
        return None
    if isinstance(v, datetime):
        return v.date()
    if isinstance(v, date):
        return v
    for fmt in ("%Y-%m-%d", "%Y/%m/%d", "%Y%m%d"):
        try:
            return datetime.strptime(str(v).strip()[:10], fmt).date()
        except ValueError:
            continue
    return None


def preview_pack(content: bytes) -> dict:
    """逐 sheet 预览行数与有效/错误分布（不入库）。"""
    sheets = _read_sheets(content)
    result = {}
    for name in SHEETS:
        rows = sheets.get(name, [])
        ok, err = 0, []
        for i, row in enumerate(rows, start=2):
            if name == "leads":
                valid = bool(_cell(row, "线索名称", "name", "线索名称*"))
            elif name == "customers":
                valid = bool(_cell(row, "客户名称", "name", "名称"))
            elif name == "contacts":
                valid = bool(_cell(row, "姓名", "name")) and bool(_cell(row, "客户名称", "customer_name"))
            elif name == "opportunities":
                valid = bool(_cell(row, "名称", "name")) and bool(_cell(row, "客户名称", "customer_name"))
            elif name == "products":
                valid = bool(_cell(row, "产品名称", "name")) and bool(_cell(row, "产品编号", "code"))
            elif name == "orders":
                valid = bool(_cell(row, "客户名称", "customer_name")) and bool(_cell(row, "产品编号", "product_code"))
            else:
                valid = False
            if valid:
                ok += 1
            else:
                err.append({"row": i, "message": "必填列缺失"})
        result[name] = {"total": len(rows), "ok": ok, "err": err}
    return result


def import_pack(db: Session, user: SysUser, content: bytes) -> dict:
    """全量入库：customers → contacts → products → leads → opportunities → orders（先主后从）。"""
    sheets = _read_sheets(content)
    counters = {n: 0 for n in SHEETS}
    name2cid: dict[str, int] = {}
    code2pid: dict[str, int] = {}
    name2contact: dict[str, int] = {}

    # customers
    for row in sheets.get("customers", []):
        name = _cell(row, "客户名称", "name", "名称")
        if not name:
            continue
        existing = db.query(CrmCustomer).filter(CrmCustomer.name == name).first()
        if existing:
            name2cid[name] = existing.id
            continue
        c = CrmCustomer(
            name=name,
            source=_cell(row, "来源", "source") or None,
            industry=_cell(row, "行业", "industry") or None,
            grade=_cell(row, "等级", "grade") or None,
            status="active",
            customer_type=_cell(row, "公司/个人", "customer_type") or "company",
            phone=_cell(row, "电话", "phone") or None,
            wechat=_cell(row, "微信", "wechat") or None,
            address=_cell(row, "地址", "address") or None,
            remark=_cell(row, "备注", "remark") or None,
            owner_id=user.id,
            created_by=user.id,
        )
        db.add(c)
        db.flush()
        name2cid[name] = c.id
        counters["customers"] += 1

    # contacts（挂 customer_name）
    for row in sheets.get("contacts", []):
        cname = _cell(row, "客户名称", "customer_name")
        cname2 = _cell(row, "姓名", "name")
        if not cname or not cname2:
            continue
        cid = name2cid.get(cname)
        if not cid:
            continue
        ct = CrmContact(
            customer_id=cid,
            name=cname2,
            phone=_cell(row, "电话", "phone") or None,
            wechat=_cell(row, "微信", "wechat") or None,
            title=_cell(row, "职位", "title") or None,
            role=_cell(row, "角色", "role") or None,
        )
        db.add(ct)
        db.flush()
        name2contact[cname2] = ct.id
        counters["contacts"] += 1

    # products
    for row in sheets.get("products", []):
        code = _cell(row, "产品编号", "code")
        name = _cell(row, "产品名称", "name")
        if not code or not name:
            continue
        existing = db.query(CrmProduct).filter(CrmProduct.code == code).first()
        if existing:
            code2pid[code] = existing.id
            continue
        p = CrmProduct(
            name=name,
            code=code,
            description=_cell(row, "功能描述", "description") or None,
            ptype={"标品": "standard", "服务": "service", "定制": "custom"}.get(
                _cell(row, "产品类型", "ptype"), "standard"
            ),
            status="on_sale",
            sale_price=float(_cell(row, "销售价格", "sale_price") or 0),
            cost_price=float(_cell(row, "成本价格", "cost_price") or 0),
            stock=int(float(_cell(row, "库存", "stock") or 0)),
        )
        db.add(p)
        db.flush()
        code2pid[code] = p.id
        counters["products"] += 1

    # leads
    for row in sheets.get("leads", []):
        name = _cell(row, "线索名称", "name", "线索名称*")
        if not name:
            continue
        db.add(CrmLead(
            name=name,
            source=_cell(row, "来源", "source") or None,
            status="new",
            phone=_cell(row, "电话", "phone") or None,
            wechat=_cell(row, "微信", "wechat") or None,
            owner_id=user.id,
            created_by=user.id,
        ))
        counters["leads"] += 1

    # opportunities（open 直接迁入；won/lost 按状态列）
    for row in sheets.get("opportunities", []):
        name = _cell(row, "名称", "name")
        cname = _cell(row, "客户名称", "customer_name")
        if not name or not cname or cname not in name2cid:
            continue
        status = {"进行中": "open", "赢单": "won", "输单": "lost"}.get(_cell(row, "状态", "status"), "open")
        o = CrmOpportunity(
            name=name,
            customer_id=name2cid[cname],
            contact_id=name2contact.get(_cell(row, "联系人姓名", "contact_name")),
            stage={"初访": "initial_visit", "方案": "proposal", "报价": "quote", "谈判": "negotiation"}.get(
                _cell(row, "阶段", "stage"), "initial_visit"
            ),
            status=status,
            amount=float(_cell(row, "金额", "amount") or 0),
            win_rate=int(float(_cell(row, "赢率", "win_rate") or 0)) or None,
            expected_date=_to_date(row.get("预计成交") or row.get("expected_date")),
            next_action=_cell(row, "下一步", "next_action") or None,
            lost_reason=_cell(row, "输单原因", "lost_reason") or None,
            competitors=_cell(row, "竞争对手", "competitors") or None,
            owner_id=user.id,
            created_by=user.id,
        )
        db.add(o)
        counters["opportunities"] += 1

    # orders（编号引擎取号）
    from app.services.numbering import next_doc_no

    for row in sheets.get("orders", []):
        cname = _cell(row, "客户名称", "customer_name")
        pcode = _cell(row, "产品编号", "product_code")
        if not cname or not pcode or cname not in name2cid or pcode not in code2pid:
            continue
        od = _to_date(row.get("订单日期") or row.get("order_date")) or date.today()
        # R19：目标库已无订单状态列，仅用原表状态推断"收没收款"
        raw_status = _cell(row, "状态", "status")
        paid_flag = raw_status in ("已支付", "已完成", "paid", "completed")
        o = CrmOrder(
            order_no=next_doc_no(db, "order"),  # 迁移也走引擎取号，保持唯一
            customer_id=name2cid[cname],
            product_id=code2pid[pcode],
            quantity=int(float(_cell(row, "数量", "quantity") or 1)),
            amount_before=float(_cell(row, "折前金额", "amount_before") or 0),
            amount_after=float(_cell(row, "折后金额", "amount_after") or 0),
            order_date=od,
            pay_status="paid" if paid_flag else "unpaid",
            owner_id=user.id,
            created_by=user.id,
        )
        db.add(o)
        counters["orders"] += 1

    db.commit()
    return counters
