"""仪表盘统计（03 §3.2 / 04 §2.10，P4）。

口径约定（验收第 2 条：各图与手工 SQL 核对一致）：
- 金额一律用**折后** amount_after，仅统计 paid/completed 订单；
- 来源分布按 customer.source 分组；等级分布按 grade 分组；
- 月度金额按 order_date 归月（近 12 个月）；
- 活跃 TOP 按近 30 天跟进次数排序。
"""

from datetime import date, datetime

from sqlalchemy import func
from sqlalchemy.orm import Session

from app.models.customer import CrmCustomer
from app.models.opportunity import CrmActivity
from app.models.order import CrmOrder
from app.models.sys import SysUser
from app.services.scoping import scoped_query


def _month_start(d: date) -> date:
    return d.replace(day=1)


def dashboard_stats(db: Session, user: SysUser) -> dict:
    today = date.today()
    m_start = _month_start(today)

    # 客户总数 / 本月新增（按 created_at）
    customer_q = scoped_query(db, user, CrmCustomer)
    customer_total = customer_q.count()
    customers_this_month = customer_q.filter(CrmCustomer.created_at >= datetime(m_start.year, m_start.month, 1)).count()

    # 本月销售额（折后，paid/completed）
    month_sales = (
        scoped_query(db, user, CrmOrder)
        .filter(
            CrmOrder.pay_status == "paid",
            CrmOrder.order_date >= m_start,
        )
        .with_entities(func.coalesce(func.sum(CrmOrder.amount_after), 0))
        .scalar()
        or 0
    )

    # 来源分布（空值归「未填」）
    source_rows = (
        customer_q.with_entities(CrmCustomer.source, func.count(CrmCustomer.id))
        .group_by(CrmCustomer.source)
        .all()
    )
    # 来源用字典标签渲染（黑盒 NEW-04：不再显示英文原始值）
    from app.models.sys import SysDictOption

    src_labels = {
        o.value: o.label
        for o in db.query(SysDictOption).filter(SysDictOption.dict_type == "customer_source").all()
    }
    source_dist = [
        {"value": src_labels.get(s, s) or "未填", "count": c}
        for s, c in sorted(source_rows, key=lambda x: -x[1])
    ]

    # 等级分布 A/B/C/D（有序档位）
    grade_rows = (
        customer_q.with_entities(CrmCustomer.grade, func.count(CrmCustomer.id))
        .group_by(CrmCustomer.grade)
        .all()
    )
    grade_map = {g: c for g, c in grade_rows if g}
    grade_dist = [
        {"grade": g, "count": grade_map.get(g, 0)} for g in ("A", "B", "C", "D")
    ]
    if any(g is None or g not in ("A", "B", "C", "D") for g, _ in grade_rows):
        grade_dist.append({"grade": "未填", "count": sum(c for g, c in grade_rows if not g or g not in "ABCD")})

    # 月度销售金额（折后，近 12 个月，含空月补 0）
    order_q = scoped_query(db, user, CrmOrder).filter(CrmOrder.pay_status == "paid")
    monthly_rows = (
        order_q.with_entities(func.date_format(CrmOrder.order_date, "%Y-%m"), func.sum(CrmOrder.amount_after))
        .filter(CrmOrder.order_date >= date(today.year - 1, today.month, 1) if today.month > 1 else date(today.year - 1, 12, 1))
        .group_by(func.date_format(CrmOrder.order_date, "%Y-%m"))
        .all()
        if db.get_bind().dialect.name == "mysql"
        else _monthly_rows_sqlite(db, user, today)
    )
    monthly_map = {m: float(a or 0) for m, a in monthly_rows}
    monthly_amount = []
    y, m = (today.year - 1, today.month + 11) if today.month > 1 else (today.year - 1, 12 + today.month - 1)
    # 生成近 12 个月序列（含当月）
    cur_y, cur_m = today.year, today.month
    months = []
    for _ in range(12):
        months.append(f"{cur_y:04d}-{cur_m:02d}")
        cur_m -= 1
        if cur_m == 0:
            cur_m, cur_y = 12, cur_y - 1
    for month_key in reversed(months):
        monthly_amount.append({"month": month_key, "amount": monthly_map.get(month_key, 0.0)})

    # 活跃 TOP（近 30 天跟进次数 + 累计成交额）——权限过滤下推 SQL，不整表载入
    from sqlalchemy import select

    since = datetime.combine(date.fromordinal(today.toordinal() - 30), datetime.min.time())
    visible_ids_sub = customer_q.with_entities(CrmCustomer.id).subquery()
    top_rows = (
        db.query(
            CrmCustomer.id,
            CrmCustomer.name,
            func.count(CrmActivity.id).label("activity_count"),
        )
        .join(CrmActivity, CrmActivity.customer_id == CrmCustomer.id)
        .filter(CrmActivity.occurred_at >= since)
        .filter(CrmCustomer.id.in_(select(visible_ids_sub)))
        .group_by(CrmCustomer.id, CrmCustomer.name)
        .order_by(func.count(CrmActivity.id).desc())
        .limit(10)
        .all()
    )
    top_ids = [cid for cid, _, _ in top_rows]
    amount_map = {
        cid: float(a or 0)
        for cid, a in db.query(CrmOrder.customer_id, func.sum(CrmOrder.amount_after))
        .filter(CrmOrder.pay_status == "paid", CrmOrder.customer_id.in_(top_ids or [0]))
        .group_by(CrmOrder.customer_id)
        .all()
    }
    active_top = [
        {"customer_id": cid, "name": name, "activity_count": cnt, "total_amount": amount_map.get(cid, 0.0)}
        for cid, name, cnt in top_rows
    ]

    return {
        "customer_total": customer_total,
        "customers_this_month": customers_this_month,
        "month_sales": float(month_sales),
        "source_dist": source_dist,
        "grade_dist": grade_dist,
        "monthly_amount": monthly_amount,
        "active_top": active_top,
    }


def _monthly_rows_sqlite(db: Session, user: SysUser, today: date) -> list:
    """SQLite 的按月聚合（strftime 等价 MySQL date_format），供测试核对。"""

    rows = (
        scoped_query(db, user, CrmOrder)
        .filter(CrmOrder.pay_status == "paid")
        .all()
    )
    acc: dict[str, float] = {}
    for o in rows:
        key = o.order_date.strftime("%Y-%m")
        acc[key] = acc.get(key, 0.0) + float(o.amount_after or 0)
    return list(acc.items())
