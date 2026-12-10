"""机会 service：CRUD + 状态机（open→won/lost 终态）+ 看板。

状态机（02 §4）：
- open → won | lost（终态，不可回退）；输单必填 lost_reason；
- stage 仅 open 可改，顺序不强制。
"""

from datetime import date, datetime

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, NotFoundError, StateConflictError
from app.models.customer import CrmCustomer
from app.models.opportunity import CrmOpportunity
from app.models.sys import SysUser
from app.schemas.opportunity import (
    KanbanCard,
    KanbanColumn,
    KanbanResponse,
    LoseRequest,
    OpportunityCreate,
    OpportunityUpdate,
)
from app.services.scoping import ensure_can_write, scoped_query
from app.services.validators import ensure_dict_value

# 字典 opp_stage 默认顺序（02 §4）
DEFAULT_STAGES = [
    ("initial_visit", "初访"),
    ("proposal", "方案"),
    ("quote", "报价"),
    ("negotiation", "谈判"),
]


def _get_owned(db: Session, user: SysUser, opp_id: int) -> CrmOpportunity:
    opp = scoped_query(db, user, CrmOpportunity).filter(CrmOpportunity.id == opp_id).first()
    if not opp:
        raise NotFoundError("机会不存在")
    return opp


def list_opportunities(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    status: str | None = None,
    stage: str | None = None,
    customer_id: int | None = None,
    owner_id: int | None = None,
    expected_from: date | None = None,
    expected_to: date | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[CrmOpportunity], int]:
    q = scoped_query(db, user, CrmOpportunity)
    from app.services.filters import apply_filters, FILTER_WHITELISTS

    q = apply_filters(q, CrmOpportunity, filters, FILTER_WHITELISTS["opportunities"])
    if owner_id is not None:  # 黑盒 BUG-6
        q = q.filter(CrmOpportunity.owner_id == owner_id)
    if status:
        q = q.filter(CrmOpportunity.status == status)
    if stage:
        q = q.filter(CrmOpportunity.stage == stage)
    if customer_id:
        q = q.filter(CrmOpportunity.customer_id == customer_id)
    if expected_from:
        q = q.filter(CrmOpportunity.expected_date >= expected_from)
    if expected_to:
        q = q.filter(CrmOpportunity.expected_date <= expected_to)
    total = q.count()
    items = (
        q.order_by(CrmOpportunity.updated_at.desc()).offset((page - 1) * page_size).limit(page_size).all()
    )
    _enrich_product_names(db, items)  # R11
    return items, total


def _ensure_products(db: Session, product_ids: list[int] | None) -> None:
    """R11：意向产品多选校验（Base 商机类型）。"""
    if not product_ids:
        return
    from app.models.product import CrmProduct

    found = {p.id for p in db.query(CrmProduct).filter(CrmProduct.id.in_(product_ids)).all()}
    missing = [pid for pid in product_ids if pid not in found]
    if missing:
        raise NotFoundError(f"意向产品不存在：{missing}")


def _enrich_product_names(db: Session, opps: list[CrmOpportunity]) -> None:
    ids: set[int] = set()
    for o in opps:
        ids.update(o.product_ids or [])
    if not ids:
        for o in opps:
            o.product_names = None  # type: ignore[attr-defined]
    else:
        from app.models.product import CrmProduct

        names = {p.id: p.name for p in db.query(CrmProduct).filter(CrmProduct.id.in_(ids)).all()}
        for o in opps:
            o.product_names = [names.get(pid) for pid in (o.product_ids or [])]  # type: ignore[attr-defined]
    # R13 Base 商机表：客户名称 + 创建人富化
    cids = {o.customer_id for o in opps if o.customer_id}
    uids = {o.owner_id for o in opps if o.owner_id}
    cust_names = {c.id: c.name for c in db.query(CrmCustomer).filter(CrmCustomer.id.in_(cids)).all()}
    user_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(uids)).all()}
    # R13：关联订单富化（每商机最新一张）
    from app.models.order import CrmOrder

    orders: dict[int, CrmOrder] = {}
    if opps:
        for od in (
            db.query(CrmOrder)
            .filter(CrmOrder.opportunity_id.in_({o.id for o in opps}))
            .order_by(CrmOrder.id.desc())
            .all()
        ):
            orders.setdefault(od.opportunity_id, od)
    for o in opps:
        o.customer_name = cust_names.get(o.customer_id)  # type: ignore[attr-defined]
        o.owner_name = user_names.get(o.owner_id)  # type: ignore[attr-defined]
        od = orders.get(o.id)
        o.order_id = od.id if od else None  # type: ignore[attr-defined]
        o.order_no = od.order_no if od else None  # type: ignore[attr-defined]


def create_opportunity(db: Session, user: SysUser, data: OpportunityCreate) -> CrmOpportunity:
    ensure_can_write(user, "opportunities", db=db)
    customer = scoped_query(db, user, CrmCustomer).filter(CrmCustomer.id == data.customer_id).first()
    if not customer:
        raise NotFoundError("客户不存在")
    if data.contact_id is not None:  # 黑盒 BUG-7：联系人须属于该客户
        from app.models.customer import CrmContact

        contact = scoped_query(db, user, CrmContact).filter(CrmContact.id == data.contact_id).first()
        if not contact:
            raise NotFoundError("联系人不存在")
        if contact.customer_id != data.customer_id:
            raise BadRequestError("联系人不属于该客户")
    ensure_dict_value(db, "opp_stage", data.stage)  # 黑盒 BUG-6：stage 白名单（防看板丢单）
    # R13：商机名称退役——未传时按「客户名·月日」自动生成（同日多商机后缀序号）
    name = data.name or f"{customer.name}·{datetime.now():%m%d}"
    if db.query(CrmOpportunity).filter(CrmOpportunity.name == name).first():
        seq = 2
        while db.query(CrmOpportunity).filter(CrmOpportunity.name == f"{name}({seq})").first():
            seq += 1
        name = f"{name}({seq})"
    _ensure_products(db, data.product_ids)  # R11
    payload = data.model_dump(exclude_unset=True)
    payload["name"] = name
    opp = CrmOpportunity(
        **payload,
        status="open",
        owner_id=user.id,
        created_by=user.id,
    )
    db.add(opp)
    db.commit()
    db.refresh(opp)
    _enrich_product_names(db, [opp])  # R11：创建响应即带意向产品名
    # R14 埋点：商机新建
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="record_created", table="crm_opportunities", record_id=opp.id,
                              record=opp, semantic="created"))
    return opp


def update_opportunity(
    db: Session, user: SysUser, opp_id: int, data: OpportunityUpdate
) -> CrmOpportunity:
    ensure_can_write(user, "opportunities", "update", db=db)
    opp = _get_owned(db, user, opp_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "opportunities", opp.owner_id, "update")
    if opp.status != "open":
        raise StateConflictError("已赢/已输的机会不可修改")
    payload = data.model_dump(exclude_unset=True)
    ensure_dict_value(db, "opp_stage", payload.get("stage"))  # 黑盒 BUG-6
    if "product_ids" in payload:  # R11
        _ensure_products(db, payload.get("product_ids"))
    if payload.get("contact_id") is not None:  # 黑盒 BUG-7
        from app.models.customer import CrmContact

        contact = scoped_query(db, user, CrmContact).filter(CrmContact.id == payload["contact_id"]).first()
        if not contact:
            raise NotFoundError("联系人不存在")
        if contact.customer_id != opp.customer_id:
            raise BadRequestError("联系人不属于该客户")
    old_stage = opp.stage
    for k, v in payload.items():
        setattr(opp, k, v)

    # stage 变更发事件（R3 转商机提醒：stage→negotiation，05 §3.1 显式动作语义）
    if "stage" in payload and payload["stage"] != old_stage:
        from app.automation.event_bus import DomainEvent, emit_or_rollback

        db.flush()
        emit_or_rollback(
            db,
            DomainEvent(
                type="field_changed",
                table="crm_opportunities",
                record_id=opp.id,
                changed_field="stage",
                old_value=old_stage,
                new_value=payload["stage"],
                record=opp,
            ),
        )
    db.commit()
    db.refresh(opp)
    return opp


def win_opportunity(db: Session, user: SysUser, opp_id: int) -> CrmOpportunity:
    ensure_can_write(user, "opportunities", "update", db=db)  # R14 修正：原默认成 create，关「编辑」也能赢单
    opp = _get_owned(db, user, opp_id)
    if opp.status != "open":
        raise StateConflictError("机会已是终态，不可重复操作")
    opp.status = "won"
    opp.won_at = datetime.now()
    from app.services.audit import write_audit

    write_audit(db, table_name="crm_opportunities", record_id=opp.id, action="state_change",
                operator_id=user.id, changed={"status": {"old": "open", "new": "won"}})
    db.commit()
    db.refresh(opp)
    # R14 埋点：商机赢单
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="field_changed", table="crm_opportunities", record_id=opp.id,
                              changed_field="status", old_value="open", new_value="won",
                              record=opp, semantic="won"))
    return opp


def lose_opportunity(db: Session, user: SysUser, opp_id: int, data: LoseRequest) -> CrmOpportunity:
    ensure_can_write(user, "opportunities", "update", db=db)  # R14 修正：原默认成 create
    opp = _get_owned(db, user, opp_id)
    if opp.status != "open":
        raise StateConflictError("机会已是终态，不可重复操作")
    if not data.lost_reason:
        raise BadRequestError("输单必填原因")
    opp.status = "lost"
    opp.lost_reason = data.lost_reason
    from app.services.audit import write_audit

    write_audit(db, table_name="crm_opportunities", record_id=opp.id, action="state_change",
                operator_id=user.id,
                changed={"status": {"old": "open", "new": "lost"}, "lost_reason": {"old": None, "new": data.lost_reason}})
    db.commit()
    db.refresh(opp)
    # R14 埋点：商机输单
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="field_changed", table="crm_opportunities", record_id=opp.id,
                              changed_field="status", old_value="open", new_value="lost",
                              record=opp, semantic="lost"))
    return opp


def to_order(db: Session, user: SysUser, opp_id: int, payload: dict) -> dict:
    """赢单转订单（03 §3.5，黑盒 BUG-12）：mode=prefill 预填返回 / create 直接创建。"""
    opp = _get_owned(db, user, opp_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "opportunities", opp.owner_id, "to_order")
    if opp.status == "lost":
        raise StateConflictError("已输单的商机不能转订单")

    ensure_can_write(user, "opportunities", "to_order", db=db)  # R13：转订单动作开关
    mode = payload.get("mode", "prefill")
    if mode not in ("prefill", "create"):
        raise BadRequestError("mode 仅支持 prefill/create")  # 黑盒 BUG-13
    if mode != "create":
        return {
            "mode": "prefill",
            "opportunity_id": opp.id,
            "customer_id": opp.customer_id,
            "contact_id": opp.contact_id,
            "amount_before": float(opp.amount or 0),
            "amount_after": float(opp.amount or 0),
            "order_date": date.today().isoformat(),
            "product_ids": opp.product_ids or [],  # R11：意向产品带入转订单预填
            "remark": f"由机会「{opp.name}」转出",
        }

    if opp.status == "open":
        # R13：赢单/输单按钮退役——转订单即赢单（真正建单时才确认成交）
        opp.status = "won"
        opp.won_at = datetime.now()

    from app.schemas.product import OrderCreate
    from app.services.order_service import create_order

    # R11：优先按多产品明细创建（商机意向产品 → 订单明细，Base 转订单预填语义）
    items = payload.get("products") or []
    if not items and not payload.get("product_id"):
        raise BadRequestError("转订单需要指定产品")
    try:
        data = OrderCreate(
            customer_id=opp.customer_id,
            contact_id=payload.get("contact_id", opp.contact_id),
            opportunity_id=opp.id,
            product_id=(items[0]["product_id"] if items else payload["product_id"]),
            quantity=(items[0].get("quantity", 1) if items else payload.get("quantity", 1)),
            products=items or None,
            amount_before=payload.get("amount_before", float(opp.amount or 0)),
            amount_after=payload.get("amount_after", float(opp.amount or 0)),
            contract_amount=payload.get("contract_amount"),  # R13 修复：转订单填写的合同总额此前被丢弃
            received_amount=payload.get("received_amount", 0),  # R13 修复：收款金额此前被丢弃
            won_at=payload.get("won_at"),  # R13：赢单日期带入订单
            remark=payload.get("remark", f"由机会「{opp.name}」转出"),
        )
    except ValueError as exc:
        # 黑盒 R4 BUG-1：折后>折前/折后≤0 等校验失败转为 4xx 业务错误，而非 500
        raise BadRequestError(str(exc).replace("Value error, ", "") or "金额校验失败") from exc
    order = create_order(db, user, data)
    from app.utils.times import dump_row

    return {"mode": "create", "order": dump_row(order)}


def kanban(db: Session, user: SysUser) -> KanbanResponse:
    """看板：按 stage 分组（open 机会），卡片含金额/赢率/下一步/逾期标记。"""
    q = scoped_query(db, user, CrmOpportunity).filter(CrmOpportunity.status == "open")
    opps = q.all()
    customer_names = {
        c.id: c.name
        for c in scoped_query(db, user, CrmCustomer)
        .filter(CrmCustomer.id.in_({o.customer_id for o in opps} or {0}))
        .all()
    }

    today = date.today()
    columns: list[KanbanColumn] = []
    for stage, label in DEFAULT_STAGES:
        cards = []
        stage_amount = 0.0
        for o in opps:
            if o.stage != stage:
                continue
            amount = float(o.amount or 0)
            stage_amount += amount
            overdue = bool(o.expected_date and o.expected_date < today)
            cards.append(
                KanbanCard(
                    id=o.id,
                    name=o.name,
                    customer=customer_names.get(o.customer_id),
                    amount=amount,
                    win_rate=o.win_rate,
                    next_action=o.next_action,
                    overdue=overdue,
                    expected_date=o.expected_date,
                )
            )
        cards.sort(key=lambda c: c.expected_date or date.max)
        columns.append(
            KanbanColumn(stage=stage, label=label, count=len(cards), amount=stage_amount, cards=cards)
        )

    total_amount = sum(c.amount for c in columns)
    won_30d = (
        scoped_query(db, user, CrmOpportunity)
        .filter(
            CrmOpportunity.status == "won",
            CrmOpportunity.won_at >= datetime.now().replace(hour=0, minute=0, second=0),
        )
        .count()
    )
    closed_30d = (
        scoped_query(db, user, CrmOpportunity)
        .filter(
            CrmOpportunity.status.in_(["won", "lost"]),
            CrmOpportunity.updated_at >= datetime.now().replace(hour=0, minute=0, second=0),
        )
        .count()
    )
    return KanbanResponse(
        columns=columns,
        summary={
            "total": len(opps),
            "total_amount": total_amount,
            "won_rate_30d": round(won_30d / closed_30d, 2) if closed_30d else 0,
        },
    )
