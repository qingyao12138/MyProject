"""Excel/CSV 导入（P2：线索导入 + 飞书历史数据迁移，02 §7）。

流程（04 §2.2）：下载模板 → 上传 → 预览对错行 → 确认入库。
列映射见 docs/08-飞书数据迁移映射.md。
"""

import csv
import io

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError
from app.models.lead import CrmLead
from app.models.sys import SysUser
from app.services.validators import PHONE_RE

# 模板列定义（下载模板 + 导入解析共用）
LEAD_COLUMNS = ["线索名称*", "来源", "电话", "微信", "公司/个人", "备注"]
PRODUCT_COLUMNS = ["产品名称*", "产品编号*", "产品类型", "产品状态", "销售价格", "成本价格", "库存", "功能描述"]

LEAD_TYPE_MAP = {"公司": "company", "个人": "personal", "company": "company", "personal": "personal"}
PTYPE_MAP = {"标品": "standard", "服务": "service", "定制": "custom",
             "standard": "standard", "service": "service", "custom": "custom"}
PSTATUS_MAP = {"上架": "on_sale", "下架": "off_sale", "on_sale": "on_sale", "off_sale": "off_sale"}


def _read_rows(content: bytes, filename: str) -> list[dict]:
    """解析 CSV 或 XLSX 为 [{列名: 值}]。解析失败返回 4xx（黑盒 BUG-2：损坏文件不 500）。"""
    name = (filename or "").lower()
    if name.endswith(".csv"):
        text = content.decode("utf-8-sig", errors="replace")
        reader = csv.DictReader(io.StringIO(text))
        return [dict(r) for r in reader]
    if name.endswith(".xlsx"):
        try:
            import openpyxl
        except ImportError:
            raise BadRequestError("服务端未安装 openpyxl，请改用 CSV 模板")
        try:
            wb = openpyxl.load_workbook(io.BytesIO(content), read_only=True, data_only=True)
            ws = wb.active
            rows = list(ws.iter_rows(values_only=True))
        except Exception as exc:  # noqa: BLE001 — 损坏文件统一 400
            raise BadRequestError(f"文件解析失败，请上传合法的 .xlsx：{exc}") from exc
        if not rows:
            return []
        headers = [str(h).strip() if h is not None else "" for h in rows[0]]
        return [dict(zip(headers, r)) for r in rows[1:] if any(v is not None for v in r)]
    raise BadRequestError("仅支持 .csv / .xlsx 文件")


def _cell(row: dict, *candidates: str) -> str:
    """按候选列名取值（兼容模板列名与飞书导出列名）。"""
    for c in candidates:
        v = row.get(c)
        if v is not None and str(v).strip() != "":
            return str(v).strip()
    return ""


def preview_leads(db: Session, content: bytes, filename: str) -> dict:
    """预览：逐行校验（与入库同套解析，黑盒 BUG-01/02），返回 ok/err 明细（不入库）。"""
    rows = _read_rows(content, filename)
    ok, err = [], []
    from app.services.validators import normalize_dict_value

    for i, row in enumerate(rows, start=2):  # 第 1 行是表头
        name = _cell(row, "线索名称*", "线索名称", "名称", "name")
        if not name:
            err.append({"row": i, "message": "线索名称为空"})
            continue
        source, source_err = normalize_dict_value(db, "lead_source", _cell(row, "来源", "source"))
        if source_err:
            err.append({"row": i, "message": source_err})
            continue
        phone = _cell(row, "电话", "phone")
        if phone and not PHONE_RE.match(phone):  # 黑盒 LEAD-01：导入预览拦截非法电话
            err.append({"row": i, "message": f"电话「{phone}」格式不正确（支持手机号、座机、400/800 号码）"})
            continue
        ctype_raw = _cell(row, "公司/个人", "customer_type")
        ctype = LEAD_TYPE_MAP.get(ctype_raw) or LEAD_TYPE_MAP.get(ctype_raw.upper() if ctype_raw else "")
        if ctype_raw and ctype is None:
            err.append({"row": i, "message": f"公司/个人「{ctype_raw}」不合法，可用：公司/个人"})
            continue
        ok.append({
            "row": i,
            "name": name,
            "source": source,
            "phone": _cell(row, "电话", "phone"),
            "wechat": _cell(row, "微信", "wechat"),
            "customer_type": ctype,
            "remark": _cell(row, "备注", "remark"),
        })
    return {"total": len(rows), "ok": ok, "err": err}


def import_leads(db: Session, user: SysUser, content: bytes, filename: str) -> dict:
    """确认入库（黑盒整改：与预览同套归一化 + name+phone 查重，行级跳过）。"""
    preview = preview_leads(db, content, filename)  # 同一套解析（黑盒 BUG-01）
    if not preview["ok"]:
        raise BadRequestError("没有可导入的有效行")
    imported, err = 0, list(preview["err"])
    for item in preview["ok"]:
        dup = (
            db.query(CrmLead)
            .filter(CrmLead.name == item["name"], CrmLead.phone == (item["phone"] or None))
            .first()
        )
        if dup:
            err.append({"row": item["row"], "message": "同名同电话线索已存在，跳过"})
            continue
        db.add(
            CrmLead(
                name=item["name"],
                source=item["source"] or None,
                phone=item["phone"] or None,
                wechat=item["wechat"] or None,
                customer_type=item["customer_type"],
                remark=item["remark"] or None,
                status="new",
                owner_id=user.id,
                created_by=user.id,
            )
        )
        db.flush()
        imported += 1
    db.commit()
    return {"imported": imported, "failed": len(err), "errors": err}

