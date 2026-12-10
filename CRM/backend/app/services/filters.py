"""R13 通用列表筛选引擎（飞书式多条件筛选）。

spec 为 JSON 字符串：[[field, op, value], ...]，多条件 AND；
field 必须在调用方给的白名单内（前端字段名 → 模型列名），防注入。
op 支持：contains / eq / ne / gt / lt / empty / notempty。
"""

import json

from sqlalchemy import String, cast, or_

OPS = {"contains", "eq", "ne", "gt", "lt", "empty", "notempty"}


def apply_filters(q, model, spec: str | None, whitelist: dict[str, str]):
    if not spec:
        return q
    try:
        conds = json.loads(spec)
    except (ValueError, TypeError):
        return q
    if not isinstance(conds, list):
        return q
    for cond in conds:
        if not isinstance(cond, (list, tuple)) or len(cond) < 3:
            continue
        field, op, value = cond[0], cond[1], cond[2]
        if field not in whitelist or op not in OPS:
            continue
        col = getattr(model, whitelist[field])
        if op == "contains":
            if value in (None, ""):
                continue
            q = q.filter(cast(col, String).like(f"%{value}%"))
        elif op == "eq":
            if value in (None, ""):
                continue
            q = q.filter(cast(col, String) == str(value))
        elif op == "ne":
            q = q.filter(or_(cast(col, String) != str(value), col.is_(None)))
        elif op == "gt":
            try:
                q = q.filter(col > type(value)(value))
            except (TypeError, ValueError):
                continue
        elif op == "lt":
            try:
                q = q.filter(col < type(value)(value))
            except (TypeError, ValueError):
                continue
        elif op == "empty":
            q = q.filter(or_(col.is_(None), cast(col, String) == ""))
        elif op == "notempty":
            q = q.filter(col.isnot(None), cast(col, String) != "")
    return q


# 各表可筛字段白名单（前端字段名 → 模型列名）
FILTER_WHITELISTS = {
    # R14 全字段可筛：覆盖各表全部业务列（JSON 列与内部 ID 列除外）
    "customers": {
        "name": "name", "source": "source", "industry": "industry",
        "main_business": "main_business", "target_group": "target_group",
        "address": "address", "website": "website", "remark": "remark", "status": "status",
        "grade": "grade", "customer_type": "customer_type", "area": "area",
        "employee_count": "employee_count", "created_at": "created_at", "updated_at": "updated_at",
    },
    "contacts": {
        "name": "name", "phone": "phone", "wechat": "wechat",
        "title": "title", "dept": "dept", "role": "role", "remark": "remark",
        "gender": "gender", "created_at": "created_at", "updated_at": "updated_at",
    },
    "activities": {
        "method": "method", "content": "content", "strategy": "strategy",
        "next_step": "next_step", "quality": "quality", "occurred_at": "occurred_at",
        "subject": "subject", "next_at": "next_at", "progress": "progress",
        "rating_urgency": "rating_urgency", "rating_funding": "rating_funding",
        "rating_decision": "rating_decision", "rating_company": "rating_company",
        "rating_product": "rating_product", "rating_personal": "rating_personal",
        "created_at": "created_at",
    },
    "opportunities": {
        "amount": "amount", "win_rate": "win_rate", "priority": "priority",
        "status": "status", "expected_date": "expected_date", "lost_reason": "lost_reason",
        "name": "name", "stage": "stage", "next_action": "next_action",
        "competitors": "competitors", "actual_amount": "actual_amount",
        "actual_date": "actual_date", "created_at": "created_at",
    },
    "orders": {
        "order_no": "order_no", "order_date": "order_date",  # R19：status 列已删
        "contract_amount": "contract_amount", "received_amount": "received_amount", "remark": "remark",
        "pay_status": "pay_status", "created_at": "created_at",
    },
    "products": {
        "name": "name", "code": "code", "description": "description",
        "ptype": "ptype", "status": "status", "sale_price": "sale_price",
        "cost_price": "cost_price", "created_at": "created_at",
    },
    "deliveries": {
        "delivery_no": "delivery_no", "status": "status", "category": "category",
        "deliver_date": "deliver_date", "remark": "remark",
        "stage": "stage", "created_at": "created_at",
    },
    "leads": {
        "name": "name", "phone": "phone", "wechat": "wechat",
        "source": "source", "status": "status", "main_business": "main_business", "remark": "remark",
        "customer_type": "customer_type", "created_at": "created_at", "updated_at": "updated_at",
    },
}
