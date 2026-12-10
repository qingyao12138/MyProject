"""订单 service（P2 核心）。

R19：订单**没有状态机**。原先的 draft/pending_pay/paid/completed/cancelled 五档
（含"paid 单向门"）已整体删除——卖服务只有「收没收钱」一件事，由
pay_status(unpaid/paid) + paid_at 表达；也因此不再有"待支付/完成/取消"
三个动作，取消错单请直接删单（或改金额备注）。
R20：支付方式（银行转账/微信/支付宝/现金）也已删除，标记支付只剩「收没收到钱」。
paid 后 PATCH 仅备注/协同人/收款金额可改（R18 起物流字段已删除）。

编号永远在服务端生成（03 §5.2）；关键变更写审计（03 §5.5）。
关联校验（黑盒 BUG-3/4）：customer/contact/opportunity 存在、归属一致、当前用户可见。
"""

from datetime import date, datetime

from sqlalchemy.orm import Session

from app.automation.event_bus import DomainEvent, emit_or_rollback
from app.core.errors import BadRequestError, NotFoundError, StateConflictError
from app.models.customer import CrmContact, CrmCustomer
from app.models.opportunity import CrmOpportunity
from app.models.order import CrmDelivery, CrmOrder
from app.models.product import CrmProduct
from app.models.sys import SysUser
from app.schemas.product import OrderCreate, OrderUpdate, PayRequest
from app.services.audit import diff_fields, write_audit
from app.services.numbering import next_doc_no
from app.services.scoping import ensure_can_write, scoped_query

# paid 后仍允许修改的字段（备注/协同人 + 收款金额——分期收款补记，R10 Base 对齐）
# R18：物流四字段已删除（卖服务不发货）
POST_PAID_EDITABLE = {
    "collaborators", "remark",
    "received_amount",
}


def _get_owned(db: Session, user: SysUser, order_id: int) -> CrmOrder:
    order = scoped_query(db, user, CrmOrder).filter(CrmOrder.id == order_id).first()
    if not order:
        raise NotFoundError("订单不存在")
    _attach_names(db, [order])
    return order


def _attach_names(db: Session, orders: list[CrmOrder]) -> None:
    """富化展示字段（黑盒 BUG-005）：订单带出客户名与产品名 + 待收金额（R10）+ 多产品明细（R11）。"""
    if not orders:
        return
    cust_ids = {o.customer_id for o in orders}
    prod_ids = {o.product_id for o in orders}
    user_ids = {o.owner_id for o in orders if o.owner_id}
    from app.models.order import CrmOrderProduct

    details = (
        db.query(CrmOrderProduct).filter(CrmOrderProduct.order_id.in_({o.id for o in orders})).all()
    )
    details_map: dict[int, list[CrmOrderProduct]] = {}
    for d in details:
        details_map.setdefault(d.order_id, []).append(d)
        prod_ids.add(d.product_id)
    cust = {c.id: c.name for c in db.query(CrmCustomer).filter(CrmCustomer.id.in_(cust_ids)).all()}
    prod = {p.id: p.name for p in db.query(CrmProduct).filter(CrmProduct.id.in_(prod_ids)).all()}
    user_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(user_ids)).all()} if user_ids else {}  # R13 创建人
    # R13：关联商机（商机名+赢单时间+赢单人）与关联交付（最新一张）富化
    opp_ids = {o.opportunity_id for o in orders if o.opportunity_id}
    opps = {p.id: p for p in db.query(CrmOpportunity).filter(CrmOpportunity.id.in_(opp_ids)).all()} if opp_ids else {}
    opp_owner_ids = {p.owner_id for p in opps.values()}
    opp_owner_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(opp_owner_ids)).all()} if opp_owner_ids else {}
    deliveries: dict[int, CrmDelivery] = {}
    if orders:
        for d in db.query(CrmDelivery).filter(CrmDelivery.order_id.in_({o.id for o in orders})).order_by(CrmDelivery.id.desc()).all():
            deliveries.setdefault(d.order_id, d)  # 取每订单最新一张
    for o in orders:
        o.customer_name = cust.get(o.customer_id)  # type: ignore[attr-defined]
        o.product_name = prod.get(o.product_id)  # type: ignore[attr-defined]
        o.owner_name = user_names.get(o.owner_id)  # type: ignore[attr-defined]
        opp = opps.get(o.opportunity_id) if o.opportunity_id else None
        o.opportunity_name = opp.name if opp else None  # type: ignore[attr-defined]
        o.won_by_name = (opp_owner_names.get(opp.owner_id) if opp else None) or user_names.get(o.owner_id)  # type: ignore[attr-defined]
        if not o.won_at:  # R13：订单自身赢单日期优先，为空回退商机赢单时间/创建时间
            o.won_at = (opp.won_at if opp and opp.won_at else None) or o.created_at
        d = deliveries.get(o.id)
        o.delivery_id = d.id if d else None  # type: ignore[attr-defined]
        o.delivery_status = d.status if d else None  # type: ignore[attr-defined]
        # R11：多产品明细（主产品始终在首位；中间表未含主产品时补齐兼容存量）
        detail_rows = sorted(details_map.get(o.id, []), key=lambda r: r.product_id != o.product_id)
        normalized = [
            {"product_id": r.product_id, "quantity": r.quantity, "price": float(r.price) if r.price is not None else None}
            for r in detail_rows
        ]
        if not any(r["product_id"] == o.product_id for r in normalized):
            normalized.insert(0, {"product_id": o.product_id, "quantity": o.quantity, "price": None})
        o.products = [  # type: ignore[attr-defined]
            {
                "product_id": r["product_id"],
                "product_name": prod.get(r["product_id"]),
                "quantity": r["quantity"],
                "price": r["price"],
            }
            for r in normalized
        ]
        # 待收金额 = 合同总额 − 收款金额（Base 公式字段等价，动态计算不落库）
        o.receivable = round(float(o.contract_amount or 0) - float(o.received_amount or 0), 2)  # type: ignore[attr-defined]


def _validate_relations(db: Session, user: SysUser, *, customer_id: int,
                        contact_id: int | None, opportunity_id: int | None) -> None:
    """关联数据存在性 + 归属一致性 + 数据权限（可见性=scoped_query）。"""
    customer = scoped_query(db, user, CrmCustomer).filter(CrmCustomer.id == customer_id).first()
    if not customer:
        raise NotFoundError("客户不存在")
    if contact_id is not None:
        contact = scoped_query(db, user, CrmContact).filter(CrmContact.id == contact_id).first()
        if not contact:
            raise NotFoundError("联系人不存在")
        if contact.customer_id != customer_id:
            raise BadRequestError("联系人不属于该客户")
    if opportunity_id is not None:
        opp = scoped_query(db, user, CrmOpportunity).filter(CrmOpportunity.id == opportunity_id).first()
        if not opp:
            raise NotFoundError("机会不存在")
        if opp.customer_id != customer_id:
            raise BadRequestError("机会不属于该客户")


def list_orders(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    pay_status: str | None = None,
    customer_id: int | None = None,
    date_from: date | None = None,
    date_to: date | None = None,
    keyword: str | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[CrmOrder], int]:
    q = scoped_query(db, user, CrmOrder)
    from app.services.filters import apply_filters, FILTER_WHITELISTS

    q = apply_filters(q, CrmOrder, filters, FILTER_WHITELISTS["orders"])
    if pay_status:
        q = q.filter(CrmOrder.pay_status == pay_status)
    if customer_id:
        q = q.filter(CrmOrder.customer_id == customer_id)
    if date_from:
        q = q.filter(CrmOrder.order_date >= date_from)
    if date_to:
        q = q.filter(CrmOrder.order_date <= date_to)
    if keyword:
        q = q.filter(CrmOrder.order_no.like(f"%{keyword}%"))
    total = q.count()
    items = (
        q.order_by(CrmOrder.order_date.desc(), CrmOrder.id.desc())
        .offset((page - 1) * page_size)
        .limit(page_size)
        .all()
    )
    _attach_names(db, items)  # 黑盒 BUG-005
    return items, total


def create_order(db: Session, user: SysUser, data: OrderCreate) -> CrmOrder:
    ensure_can_write(user, "orders", db=db)
    _validate_relations(
        db, user,
        customer_id=data.customer_id,
        contact_id=data.contact_id,
        opportunity_id=data.opportunity_id,
    )
    # R11：多产品明细（订单「关联产品」多对多）。传入 products 时以明细为准：
    # 主产品=明细首个；product_id/quantity 同步为主产品，保证存量链路（交付/统计）不变。
    items = data.products or []
    product_map: dict[int, CrmProduct] = {}
    for it in items:
        p = db.query(CrmProduct).filter(CrmProduct.id == it.product_id).first()
        if not p:
            raise NotFoundError(f"产品 {it.product_id} 不存在")
        if p.status != "on_sale":
            raise BadRequestError(f"产品「{p.name}」已下架，不可下单")  # 黑盒 BUG-11
        product_map[it.product_id] = p
    main_product_id = items[0].product_id if items else data.product_id
    main_quantity = items[0].quantity if items else (data.quantity or 1)
    if not items:
        product = db.query(CrmProduct).filter(CrmProduct.id == data.product_id).first()
        if not product:
            raise NotFoundError("产品不存在")
        if product.status != "on_sale":
            raise BadRequestError("产品已下架，不可下单")  # 黑盒 BUG-11
        product_map[data.product_id] = product
    # R11：互联网产品不管理库存——移除库存校验与扣减（黑盒 BUG-11 逻辑退役）

    payload = data.model_dump(exclude_unset=True)
    payload.pop("products", None)
    order_date = payload.pop("order_date", None) or date.today()

    # 金额缺省按 明细合计/产品售价×数量 联动（黑盒 BUG-8 + R11 多产品）
    if items:
        default_amount = sum(
            (i.price if i.price is not None else float(product_map[i.product_id].sale_price)) * i.quantity
            for i in items
        )
    else:
        default_amount = float(product_map[data.product_id].sale_price) * main_quantity
    if "amount_before" not in payload:
        payload["amount_before"] = round(default_amount, 2)
    if "amount_after" not in payload:
        payload["amount_after"] = payload["amount_before"]
    payload["product_id"] = main_product_id
    payload["quantity"] = main_quantity
    # R10 Base 对齐：合同总额缺省=折后成交额
    if payload.get("contract_amount") is None:
        payload["contract_amount"] = payload["amount_after"]
    payload.setdefault("received_amount", 0)

    if float(payload.get("amount_after") or 0) <= 0:
        # 黑盒 ORD-01：联动出 0 元同样拦截（如 0 价产品），避免 0 元单永久卡在待支付
        raise BadRequestError("折后金额必须大于 0 元（请检查产品售价或手动填写成交金额）")

    order_no = next_doc_no(db, "order")  # 服务端取号（行锁，防重号）
    order = CrmOrder(
        **payload,
        order_no=order_no,
        pay_status="unpaid",
        order_date=order_date,
        owner_id=user.id,
        created_by=user.id,
    )
    db.add(order)
    db.flush()
    # R11：写多产品明细
    from app.models.order import CrmOrderProduct

    for it in items:
        db.add(
            CrmOrderProduct(
                order_id=order.id,
                product_id=it.product_id,
                quantity=it.quantity,
                price=it.price,
            )
        )
    write_audit(
        db,
        table_name="crm_orders",
        record_id=order.id,
        action="create",
        operator_id=user.id,
        changed={"order_no": {"old": None, "new": order_no}},
    )
    db.commit()
    db.refresh(order)
    _attach_names(db, [order])
    # R14 埋点：订单创建
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="record_created", table="crm_orders", record_id=order.id,
                              record=order, semantic="created"))
    return order


def update_order(db: Session, user: SysUser, order_id: int, data: OrderUpdate) -> CrmOrder:
    ensure_can_write(user, "orders", "update", db=db)
    order = _get_owned(db, user, order_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "orders", order.owner_id, "update")
    payload = data.model_dump(exclude_unset=True)

    if order.pay_status == "paid":  # R19：原按 status in (paid, completed)，改看收款是否已发生
        forbidden = set(payload) - POST_PAID_EDITABLE
        if forbidden:
            raise StateConflictError(f"支付后仅备注/协同人/收款金额可改（{'、'.join(sorted(forbidden))}）")
    if "amount_after" in payload and float(payload["amount_after"] or 0) <= 0:
        raise BadRequestError("折后金额必须大于 0 元")  # 黑盒 ORD-01

    old = {k: getattr(order, k) for k in payload}
    for k, v in payload.items():
        setattr(order, k, v)
    changed = diff_fields(old, payload)
    if changed:
        write_audit(
            db,
            table_name="crm_orders",
            record_id=order.id,
            action="update",
            operator_id=user.id,
            changed=changed,
        )
    db.commit()
    db.refresh(order)
    _attach_names(db, [order])
    return order


def pay_order(db: Session, user: SysUser, order_id: int, data: PayRequest) -> dict:
    """标记支付：一次性把「未收款」变「已收款」，不可回退（R19：原 paid 单向门改由 pay_status 承担）。

    自动化与支付同事务：规则执行异常 → 支付整体回滚（验收第 3 条）。
    """
    ensure_can_write(user, "orders", "mark_paid", db=db)
    order = _get_owned(db, user, order_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "orders", order.owner_id, "mark_paid")
    if order.pay_status == "paid":
        raise StateConflictError("订单已收款，禁止重复操作/回退")
    if float(order.amount_after or 0) <= 0:
        raise BadRequestError("订单金额为 0，不允许支付")  # 黑盒 BUG-8

    paid_at = data.paid_at or datetime.now()
    if paid_at.date() < order.order_date:
        raise BadRequestError("支付时间不能早于订单日期")  # 黑盒 BUG-18

    order.pay_status = "paid"
    order.paid_at = paid_at
    # R10 Base 对齐：标记支付=全额收款，收款金额联动补齐（此前未手记时）
    if float(order.received_amount or 0) < float(order.contract_amount or 0):
        order.received_amount = order.contract_amount
    write_audit(
        db,
        table_name="crm_orders",
        record_id=order.id,
        action="state_change",
        operator_id=user.id,
        changed={"pay_status": {"old": "unpaid", "new": "paid"}},
    )
    db.flush()

    # R11：互联网产品不管理库存——支付不再扣减库存（原黑盒 BUG-11 联动退役）

    # 事件：订单 pay_status→paid（05 §3.1）。R1 自动交单在此消费；异常随事务回滚。
    runs = emit_or_rollback(
        db,
        DomainEvent(
            type="field_changed",
            table="crm_orders",
            record_id=order.id,
            changed_field="pay_status",
            old_value="unpaid",
            new_value="paid",
            record=order,
        ),
    )
    db.commit()
    db.refresh(order)
    _attach_names(db, [order])  # R10：pay 响应带客户/产品名与待收金额

    # 同响应带回自动生成的交付单（03 §4.2）
    delivery = (
        db.query(CrmDelivery).filter(CrmDelivery.order_id == order.id, CrmDelivery.is_auto.is_(True)).first()
    )
    if delivery:
        from app.services.delivery_service import _attach_names as _attach_delivery

        _attach_delivery(db, [delivery])  # R10：带阶段中文/提单人回填
    return {"order": order, "delivery": delivery, "automation_runs": runs}


def to_delivery(db: Session, user: SysUser, order_id: int) -> CrmDelivery:
    """R13 手动转交付（Base「操作=转交付」）：为订单创建交付单。

    与 R1 自动交单（订单支付时 DSL 规则生成）同构：is_auto=False，提单人=操作人。
    幂等：该订单已有交付单（无论自动/手动）则拒绝。
    """
    order = _get_owned(db, user, order_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "orders", order.owner_id, "to_delivery")
    ensure_can_write(user, "orders", "to_delivery", db=db)  # R13：转交付动作开关
    from app.services.delivery_service import auto_category

    exists = db.query(CrmDelivery).filter(CrmDelivery.order_id == order.id).first()
    if exists:
        raise StateConflictError(f"该订单已有交付单 {exists.delivery_no}，请在交付页查看")
    delivery = CrmDelivery(
        delivery_no=next_doc_no(db, "delivery"),
        order_id=order.id,
        customer_id=order.customer_id,
        contact_id=order.contact_id,
        product_id=order.product_id,
        quantity=order.quantity,
        deliver_date=None,
        status="pending",
        stage="waiting",  # R10：默认「等待分配」
        submitter_id=user.id,
        submit_at=datetime.now(),
        category=auto_category(db, order.customer_id),
        is_auto=False,
        owner_id=order.owner_id,
        remark="手动转交付",
    )
    db.add(delivery)
    db.commit()
    db.refresh(delivery)
    # R14 埋点：交付新建（手动转交付与自动交单同口径，均可触发「自动开荒」等规则）
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="record_created", table="crm_deliveries", record_id=delivery.id,
                              record=delivery, semantic="created"))
    return delivery


def upload_contract(db: Session, user: SysUser, order_id: int, filename: str, content: bytes) -> CrmOrder:
    """R13 合同附件：保存到 UPLOAD_DIR，文件名落库（覆盖式上传）。"""
    import os
    import uuid

    from app.core.config import get_settings

    order = _get_owned(db, user, order_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "orders", order.owner_id, "upload_contract")
    ensure_can_write(user, "orders", "upload_contract", db=db)  # R13：上传合同动作开关
    settings = get_settings()
    os.makedirs(settings.UPLOAD_DIR, exist_ok=True)
    # 文件名安全：uuid 前缀 + 去路径分隔符的原名
    safe = filename.replace("\\", "_").replace("/", "_").strip() or "contract"
    stored = f"order{order.id}_{uuid.uuid4().hex[:8]}_{safe}"
    with open(os.path.join(settings.UPLOAD_DIR, stored), "wb") as f:
        f.write(content)
    # 覆盖上传时清理旧文件（失败不阻断）
    if order.contract_file:
        try:
            os.remove(os.path.join(settings.UPLOAD_DIR, order.contract_file))
        except OSError:
            pass
    order.contract_file = stored
    db.commit()
    db.refresh(order)
    _attach_names(db, [order])
    return order
