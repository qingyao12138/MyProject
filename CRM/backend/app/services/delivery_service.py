"""交付 service（P3）。

- category 由系统按客户历史交付自动判定（02 §3.8）：首单=开荒 pioneer，非首单=复购 repurchase；
- 状态机（02 §4）：pending → delivering → delivered；cancelled 任意态可进；delivered 终态。
- R10 Base 对齐：stage（10 段交付阶段，字典 delivery_stage）人工逐段推进不强制顺序；
  提单人/提单日期创建时带入（=订单创建人/时间）；开始交付（pending→delivering）时补记接单日期。
"""

from datetime import date, datetime

from sqlalchemy import func, or_
from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, NotFoundError, StateConflictError
from app.models.customer import CrmCustomer
from app.models.order import CrmDelivery, CrmOrder
from app.models.product import CrmProduct
from app.models.sys import SysUser
from app.schemas.delivery import DeliveryUpdate
from app.services.audit import diff_fields, write_audit
from app.services.scoping import ensure_can_write, scoped_query


def auto_category(db: Session, customer_id: int) -> str:
    """按客户历史交付自动判定开荒/复购（R1/R2 依赖此判定）。"""
    if not customer_id:
        return "pioneer"
    count = (
        db.query(func.count(CrmDelivery.id))
        .filter(CrmDelivery.customer_id == customer_id, CrmDelivery.status != "cancelled")
        .scalar()
        or 0
    )
    return "pioneer" if count == 0 else "repurchase"


def _get_owned(db: Session, user: SysUser, delivery_id: int) -> CrmDelivery:
    d = scoped_query(db, user, CrmDelivery).filter(CrmDelivery.id == delivery_id).first()
    if not d:
        raise NotFoundError("交付单不存在")
    _attach_names(db, [d])
    return d


def _attach_names(db: Session, rows: list[CrmDelivery]) -> None:
    """富化展示字段（黑盒 BUG-009）：交付单带出客户名/订单号/产品名 + 阶段中文（R10）。"""
    if not rows:
        return
    cust = {
        c.id: c.name
        for c in db.query(CrmCustomer).filter(CrmCustomer.id.in_({r.customer_id for r in rows})).all()
    }
    orders = {
        o.id: o
        for o in db.query(CrmOrder).filter(CrmOrder.id.in_({r.order_id for r in rows if r.order_id})).all()
    }
    prod = {
        p.id: p.name
        for p in db.query(CrmProduct).filter(CrmProduct.id.in_({r.product_id for r in rows})).all()
    }
    from app.models.sys import SysUser
    from app.services.dict_service import get_dict_map

    stage_labels = get_dict_map(db, "delivery_stage")
    # R11：提单人/交付人（owner=接单人）名称富化
    user_ids = set()
    for r in rows:
        if r.submitter_id:
            user_ids.add(r.submitter_id)
        user_ids.add(r.owner_id)
    user_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(user_ids)).all()} if user_ids else {}
    for r in rows:
        r.submitter_name = user_names.get(r.submitter_id)  # type: ignore[attr-defined]
        r.owner_name = user_names.get(r.owner_id)  # type: ignore[attr-defined]
    for r in rows:
        r.customer_name = cust.get(r.customer_id)  # type: ignore[attr-defined]
        order = orders.get(r.order_id)
        r.order_no = order.order_no if order else None  # type: ignore[attr-defined]
        # R10 Base 对齐：提单人/提单日期缺省回填自订单（存量数据自愈）
        if order is not None:
            if r.submitter_id is None:
                r.submitter_id = order.created_by  # type: ignore[attr-defined]
            if r.submit_at is None:
                r.submit_at = order.created_at  # type: ignore[attr-defined]
        r.product_name = prod.get(r.product_id)  # type: ignore[attr-defined]
        r.stage_label = stage_labels.get(r.stage)  # type: ignore[attr-defined]


def list_deliveries(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    status: str | None = None,
    category: str | None = None,
    keyword: str | None = None,
    order_id: int | None = None,
    customer_id: int | None = None,
    date_from: date | None = None,
    date_to: date | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[CrmDelivery], int]:
    q = scoped_query(db, user, CrmDelivery)
    from app.services.filters import apply_filters, FILTER_WHITELISTS

    q = apply_filters(q, CrmDelivery, filters, FILTER_WHITELISTS["deliveries"])
    if order_id is not None:  # 黑盒 BUG-6
        q = q.filter(CrmDelivery.order_id == order_id)
    if customer_id is not None:
        q = q.filter(CrmDelivery.customer_id == customer_id)
    if status:
        q = q.filter(CrmDelivery.status == status)
    if category:
        q = q.filter(CrmDelivery.category == category)
    if keyword:
        q = q.filter(
            or_(CrmDelivery.delivery_no.like(f"%{keyword}%"), CrmDelivery.remark.like(f"%{keyword}%"))
        )
    if date_from:
        q = q.filter(CrmDelivery.deliver_date >= date_from)
    if date_to:
        q = q.filter(CrmDelivery.deliver_date <= date_to)
    total = q.count()
    items = (
        q.order_by(CrmDelivery.deliver_date.asc(), CrmDelivery.id.desc())
        .offset((page - 1) * page_size)
        .limit(page_size)
        .all()
    )
    _attach_names(db, items)  # 黑盒 BUG-009
    return items, total


# delivered 终态（退货走新记录+备注）；cancelled 任意态可进
# 黑盒 NEW-10：严格 pending → delivering → delivered，不允许跳跃
_TRANSITIONS = {
    "delivering": {"pending"},
    "delivered": {"delivering"},
    "cancelled": {"pending", "delivering"},
}

# 黑盒 DELV-01：对外提示用中文状态名，不暴露英文状态码
_STATUS_LABELS = {"pending": "待交付", "delivering": "交付中", "delivered": "已交付", "cancelled": "已取消"}
_FLOW_HINT = "请按「待交付 → 开始交付（交付中）→ 完成交付（已交付）」顺序流转"


def update_delivery(
    db: Session, user: SysUser, delivery_id: int, data: DeliveryUpdate
) -> CrmDelivery:
    """状态流转/日期/协同人/备注。category 不可改（创建时自动判定）。"""
    ensure_can_write(user, "deliveries", "update", db=db)
    d = _get_owned(db, user, delivery_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "deliveries", d.owner_id, "update")
    payload = data.model_dump(exclude_unset=True)

    if "status" in payload and payload["status"] != d.status:
        to = payload["status"]
        if to not in _TRANSITIONS:
            raise StateConflictError(f"非法状态 {to}")
        if d.status not in _TRANSITIONS[to]:
            raise StateConflictError(
                f"「{_STATUS_LABELS.get(d.status, d.status)}」不可直接流转到"
                f"「{_STATUS_LABELS.get(to, to)}」，{_FLOW_HINT}"  # 黑盒 DELV-01
            )
        if d.status == "delivered":
            raise StateConflictError("已交付为终态，退货请新建交付单并备注")
        if to == "delivered" and not (d.deliver_date or payload.get("deliver_date")):
            raise BadRequestError("完成交付前请先设置交付日期")  # 黑盒 NEW-10
        # R10 Base 对齐：接单（开始交付）时补记接单日期与接单人（owner 即交付人）
        if to == "delivering" and d.accepted_at is None:
            payload["accepted_at"] = datetime.now()
            payload["owner_id"] = user.id

    # R10 Base 对齐：stage 合法性校验（字典 delivery_stage，人工推进不强制顺序）
    if "stage" in payload:
        from app.services.validators import ensure_dict_value

        ensure_dict_value(db, "delivery_stage", payload["stage"])

    old = {k: getattr(d, k) for k in payload}
    for k, v in payload.items():
        setattr(d, k, v)
    changed = diff_fields(old, payload)
    if changed:
        write_audit(
            db,
            table_name="crm_deliveries",
            record_id=d.id,
            action="state_change" if "status" in changed else "update",
            operator_id=user.id,
            changed=changed,
        )
    db.commit()
    db.refresh(d)
    _attach_names(db, [d])
    return d
