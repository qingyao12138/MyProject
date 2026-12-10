"""R13 权限二期：字段级 ACL（可编辑/只读/脱敏/隐藏）。

- 存储：sys_user_field_acl(user_id, table_name, field_name, mode)
- mode ∈ edit（默认，可编辑）/ readonly（只读可见）/ mask（脱敏）/ hide（后端不返回）
- 响应过滤：FastAPI 中间件按 URL 推断表名，递归脱敏/剔除字段
"""

import re

from sqlalchemy.orm import Session

from app.models.sys import SysUser, SysUserFieldAcl

# 每张表的全量业务字段（与数据库列一一对应；系统字段 id/owner/时间戳 不开放配置）
FIELD_ACL_DEFS: dict[str, list[tuple[str, str, str]]] = {
    # (字段名, 界面标签, 类型)  类型: phone/text/money/date
    "customers": [
        ("name", "客户名称", "text"), ("source", "客户来源", "text"),
        ("industry", "所属行业", "text"), ("grade", "客户等级", "text"),
        ("status", "客户状态", "text"), ("customer_type", "客户类型", "text"),
        ("area", "面积", "money"), ("employee_count", "员工数", "money"),
        ("phone", "电话", "phone"), ("wechat", "微信", "phone"),
        ("address", "经营地址", "text"), ("website", "官方网站", "text"),
        ("profile_tags", "客户方特征", "text"), ("main_business", "主营业务", "text"),
        ("target_group", "面向群体", "text"), ("remark", "备注", "text"),
    ],
    "contacts": [
        ("name", "姓名", "text"), ("phone", "手机", "phone"),
        ("wechat", "微信", "phone"), ("title", "职务", "text"),
        ("role", "身份", "text"), ("dept", "部门", "text"),
        ("gender", "性别", "text"), ("birthday", "生日", "date"),
        ("is_primary", "主联系人", "text"), ("profile_tags", "联系特征", "text"),
        ("remark", "备注", "text"),
    ],
    "activities": [
        ("subject", "主题", "text"), ("method", "跟单方式", "text"),
        ("content", "沟通内容", "text"), ("checklist", "话题勾选", "text"),
        ("rating_urgency", "需求紧迫度", "text"), ("rating_funding", "资金敏感度", "text"),
        ("rating_decision", "决策精准度", "text"), ("rating_company", "公司认可度", "text"),
        ("rating_product", "产品认可度", "text"), ("rating_personal", "个人认可度", "text"),
        ("progress", "跟单进度", "money"), ("quality", "跟单质量", "text"),
        ("strategy", "应对策略", "text"), ("next_step", "下一步工作", "text"),
        ("occurred_at", "跟单日期", "date"), ("next_at", "下次跟进", "date"),
    ],
    "opportunities": [
        ("name", "商机名称", "text"), ("stage", "阶段", "text"),
        ("status", "状态", "text"), ("amount", "商机金额", "money"),
        ("win_rate", "赢率预测", "money"), ("expected_date", "预计成交日期", "date"),
        ("next_action", "下一步", "text"), ("lost_reason", "丢单分析", "text"),
        ("competitors", "竞品", "text"), ("priority", "优先程度", "text"),
        ("actual_amount", "实际成交金额", "money"), ("actual_date", "实际成交日期", "date"),
        ("won_at", "赢单日期", "date"), ("remark", "备注", "text"),
    ],
    "orders": [
        ("order_no", "订单编号", "text"), ("order_date", "下单日期", "date"),
        ("pay_status", "支付状态", "text"), ("paid_at", "支付时间", "date"),
        ("amount_before", "折前金额", "money"), ("amount_after", "折后金额", "money"),
        ("contract_amount", "合同总额", "money"), ("received_amount", "收款金额", "money"),
        ("contract_file", "合同附件", "text"), ("won_at", "赢单日期", "date"),
        ("remark", "备注", "text"),
    ],
    "products": [
        ("name", "产品名称", "text"), ("code", "产品编号", "text"),
        ("description", "功能描述", "text"), ("ptype", "产品类型", "text"),
        ("status", "产品状态", "text"), ("sale_price", "销售价格", "money"),
        ("cost_price", "成本价格", "money"), ("stock", "库存", "money"),
    ],
    "deliveries": [
        ("delivery_no", "交付编号", "text"), ("deliver_date", "交付日期", "date"),
        ("status", "交付状态", "text"), ("stage", "交付阶段", "text"),
        ("category", "订单类型", "text"), ("submit_at", "提单日期", "date"),
        ("accepted_at", "接单日期", "date"), ("remark", "备注", "text"),
    ],
    "leads": [
        ("name", "线索名称", "text"), ("phone", "电话", "phone"),
        ("wechat", "微信", "phone"), ("source", "来源", "text"),
        ("status", "状态", "text"), ("main_business", "主营", "text"),
        ("website", "网站", "text"), ("address", "地址", "text"),
        ("remark", "备注", "text"),
    ],
}

FIELD_MODES = ["edit", "readonly", "mask", "hide"]
FIELD_MODE_LABELS = {"edit": "可编辑", "readonly": "只读", "mask": "脱敏", "hide": "隐藏"}

VALID_FIELDS: dict[str, set[str]] = {t: {f for f, _, _ in cols} for t, cols in FIELD_ACL_DEFS.items()}

# URL 路径前缀 → 表名（中间件推断）
_URL_TABLE = [
    (re.compile(r"^/api/v1/customers"), "customers"),
    (re.compile(r"^/api/v1/contacts"), "contacts"),
    (re.compile(r"^/api/v1/activities"), "activities"),
    (re.compile(r"^/api/v1/opportunities"), "opportunities"),
    (re.compile(r"^/api/v1/orders"), "orders"),
    (re.compile(r"^/api/v1/products"), "products"),
    (re.compile(r"^/api/v1/deliveries"), "deliveries"),
    (re.compile(r"^/api/v1/leads"), "leads"),
]

# 嵌套字段名 → 表名（响应递归时切换上下文）
_NESTED_TABLE = {
    "contacts": "contacts", "customer": "customers", "contact": "contacts",
    "items": None,  # 跟随外层
}


def load_field_acls(db: Session, user: SysUser) -> dict[tuple[str, str], str]:
    """{(table, field): mode}——无个人配置时返回空（=全部可编辑）。"""
    rows = db.query(SysUserFieldAcl).filter(SysUserFieldAcl.user_id == user.id).all()
    return {(r.table_name, r.field_name): r.mode for r in rows}


def mask_value(v, vtype: str):
    """脱敏：手机/微信保留前3后4；金额与文本打码。"""
    if v is None:
        return v
    s = str(v)
    if vtype == "phone" and len(s) >= 7:
        return s[:3] + "****" + s[-4:]
    return "***"


def table_for_url(path: str) -> str | None:
    for pat, table in _URL_TABLE:
        if pat.match(path):
            return table
    return None


def apply_field_acls(data, table: str, acls: dict[tuple[str, str], str]) -> dict:
    """递归过滤响应结构：hide 剔除、mask 脱敏；嵌套对象按 _NESTED_TABLE 切表。"""
    if isinstance(data, list):
        return [apply_field_acls(x, table, acls) for x in data]
    if not isinstance(data, dict):
        return data
    out = {}
    for k, v in data.items():
        # 嵌套表切换
        child_table = table
        if k in _NESTED_TABLE and _NESTED_TABLE[k]:
            child_table = _NESTED_TABLE[k]
        mode = acls.get((table, k))
        if mode == "hide":
            continue
        if mode == "mask" and k in VALID_FIELDS.get(table, set()):
            ftype = next((t for f, _, t in FIELD_ACL_DEFS.get(table, []) if f == k), "text")
            out[k] = mask_value(v, ftype) if not isinstance(v, (list, dict)) else "***"
        else:
            out[k] = apply_field_acls(v, child_table, acls)
    return out
