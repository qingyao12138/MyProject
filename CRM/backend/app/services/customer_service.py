"""客户与联系人 service：CRUD、查重提示、客户 360。"""

from sqlalchemy import func, or_
from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, ForbiddenError, NotFoundError
from app.models.customer import CrmContact, CrmCustomer
from app.models.opportunity import CrmActivity, CrmOpportunity
from app.models.order import CrmDelivery, CrmOrder
from app.models.sys import SysUser
from app.schemas.customer import ContactCreate, ContactUpdate, CustomerCreate, CustomerUpdate
from app.services.filters import FILTER_WHITELISTS
from app.services.scoping import ensure_can_write, scoped_query
from app.services.validators import ensure_dict_value


def _get_owned_customer(db: Session, user: SysUser, customer_id: int) -> CrmCustomer:
    customer = scoped_query(db, user, CrmCustomer).filter(CrmCustomer.id == customer_id).first()
    if not customer:
        raise NotFoundError("客户不存在")
    return customer


def list_customers(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    grade: str | None = None,
    status: str | None = None,
    industry: str | None = None,
    keyword: str | None = None,
    owner_id: int | None = None,
    customer_type: str | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[dict], int]:
    q = scoped_query(db, user, CrmCustomer)
    if owner_id is not None:  # 黑盒 BUG-6
        q = q.filter(CrmCustomer.owner_id == owner_id)
    if customer_type:
        q = q.filter(CrmCustomer.customer_type == customer_type)
    if grade:
        q = q.filter(CrmCustomer.grade == grade)
    if status:
        q = q.filter(CrmCustomer.status == status)
    if industry:
        q = q.filter(CrmCustomer.industry == industry)
    if keyword:
        like = f"%{keyword}%"
        q = q.filter(or_(CrmCustomer.name.like(like), CrmCustomer.phone.like(like), CrmCustomer.wechat.like(like)))
    from app.services.filters import apply_filters

    q = apply_filters(q, CrmCustomer, filters, FILTER_WHITELISTS["customers"])
    total = q.count()
    rows = q.order_by(CrmCustomer.updated_at.desc()).offset((page - 1) * page_size).limit(page_size).all()

    # R13：联系人一次批量取回（主联系人优先），列表「联系人」列可点击弹详情（带 id）
    cids = [c.id for c in rows]
    contacts_by_cust: dict[int, list[dict]] = {}
    if cids:
        for cust_id, cid, nm, _p in (
            db.query(CrmContact.customer_id, CrmContact.id, CrmContact.name, CrmContact.is_primary)
            .filter(CrmContact.customer_id.in_(cids))
            .order_by(CrmContact.is_primary.desc(), CrmContact.id)
            .all()
        ):
            contacts_by_cust.setdefault(cust_id, []).append({"id": cid, "name": nm, "is_primary": bool(_p)})

    items = []
    # R13：拓单人/修改人名称一次批量取回（客户页全平铺列展示）
    uids: set[int] = set()
    for c in rows:
        uids.add(c.owner_id)
        if getattr(c, "updated_by", None):
            uids.add(c.updated_by)
    user_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(uids)).all()} if uids else {}
    from app.services.perms import load_user_perms, read_scope

    perms = load_user_perms(db, user)
    # R14-B：商机/订单/交付各按自己的生效范围统计——客户表上的数字必须与点开后的列表同口径，
    # 否则会出现「看得到金额/条数、点开却是空的」（越权观感 + 数据泄露）。
    opp_amounts_map: dict[int, list[float]] = {}
    open_opp_counts: dict[int, int] = {}
    if cids and read_scope(perms, "opportunities") != "none":
        for o in (
            scoped_query(db, user, CrmOpportunity)
            .filter(CrmOpportunity.customer_id.in_(cids))
            .order_by(CrmOpportunity.id.desc())
            .all()
        ):
            opp_amounts_map.setdefault(o.customer_id, []).append(float(o.amount))
            if o.status == "open":
                open_opp_counts[o.customer_id] = open_opp_counts.get(o.customer_id, 0) + 1
    order_nos_map: dict[int, list] = {}
    order_ids_map: dict[int, list] = {}
    order_counts: dict[int, int] = {}
    paid_amounts: dict[int, float] = {}
    if cids and read_scope(perms, "orders") != "none":
        for o in (
            scoped_query(db, user, CrmOrder)
            .filter(CrmOrder.customer_id.in_(cids))
            .order_by(CrmOrder.id.desc())
            .all()
        ):
            order_nos_map.setdefault(o.customer_id, []).append(o.order_no)
            order_ids_map.setdefault(o.customer_id, []).append(o.id)
            order_counts[o.customer_id] = order_counts.get(o.customer_id, 0) + 1
            if o.pay_status == "paid":  # R19：原按 status in (paid, completed)
                paid_amounts[o.customer_id] = paid_amounts.get(o.customer_id, 0.0) + float(o.amount_after)
    delivery_counts: dict[int, int] = {}
    if cids and read_scope(perms, "deliveries") != "none":
        for d in scoped_query(db, user, CrmDelivery).filter(CrmDelivery.customer_id.in_(cids)).all():
            delivery_counts[d.customer_id] = delivery_counts.get(d.customer_id, 0) + 1
    # R13：跟进统计（次数/最近一次）批量富化——客户表「跟进」列
    # R14：跟进模块整体关闭（activities.read=none）时不展示次数，避免「写着 3 次、点开 403」
    follow_visible = read_scope(perms, "activities") != "none"
    follow_stats: dict[int, list] = {}
    if cids and follow_visible:
        for fcid, occ in (
            db.query(CrmActivity.customer_id, CrmActivity.occurred_at)
            .filter(CrmActivity.customer_id.in_(cids))
            .all()
        ):
            follow_stats.setdefault(fcid, []).append(occ)
    for c in rows:
        contacts = contacts_by_cust.get(c.id, [])
        occs = sorted(follow_stats.get(c.id, []))
        contact_count = len(contacts)
        total_amount = paid_amounts.get(c.id, 0.0)
        items.append(
            {
                **{col.name: getattr(c, col.name) for col in c.__table__.columns},
                "contacts": contacts,
                "contact_count": contact_count,
                "open_opp_count": open_opp_counts.get(c.id, 0),
                "total_amount": float(total_amount),
                "follow_count": len(occs),
                "last_follow_at": occs[-1] if occs else None,
                "order_count": order_counts.get(c.id, 0),
                "delivery_count": delivery_counts.get(c.id, 0),
                "opp_amount": sum(opp_amounts_map.get(c.id, [])),
                "opp_amounts": opp_amounts_map.get(c.id, []),
                "order_nos": order_nos_map.get(c.id, []),
                "order_ids": order_ids_map.get(c.id, []),
                "owner_name": user_names.get(c.owner_id) or f"#{c.owner_id}",
                "updated_by_name": user_names.get(getattr(c, "updated_by", None) or -1),
            }
        )
    return items, total


def find_duplicates(db: Session, user: SysUser, data: CustomerCreate) -> list[dict]:
    """查重提示（不阻断，03 §3.4）。名称/电话/微信三维度（黑盒 BUG-7：补名称）。"""
    matches = []
    seen: set[int] = set()

    def add(c, reason: str):
        if c.id not in seen:
            seen.add(c.id)
            matches.append({"customer_id": c.id, "name": c.name, "reason": reason})

    if data.name:
        for c in scoped_query(db, user, CrmCustomer).filter(CrmCustomer.name == data.name).limit(3):
            add(c, "name")
    if data.phone:
        for c in scoped_query(db, user, CrmCustomer).filter(CrmCustomer.phone == data.phone).limit(3):
            add(c, "phone")
    if data.wechat:
        for c in scoped_query(db, user, CrmCustomer).filter(CrmCustomer.wechat == data.wechat).limit(3):
            add(c, "wechat")
    return matches


def _ensure_tags(db: Session, dict_type: str, tags: list[str] | None) -> None:
    """R10 Base 对齐：画像标签逐项字典校验。"""
    for tag in tags or []:
        ensure_dict_value(db, dict_type, tag)


def create_customer(db: Session, user: SysUser, data: CustomerCreate) -> tuple[CrmCustomer, list[dict]]:
    ensure_can_write(user, "customers", db=db)
    ensure_dict_value(db, "customer_source", data.source)  # 黑盒 BUG-6
    ensure_dict_value(db, "industry", data.industry)
    _ensure_tags(db, "customer_profile", data.profile_tags)  # R10
    warning = find_duplicates(db, user, data)
    customer = CrmCustomer(
        **data.model_dump(exclude_unset=True),
        status="active",
        owner_id=user.id,
        created_by=user.id,
    )
    db.add(customer)
    db.flush()
    from app.services.audit import write_audit

    write_audit(db, table_name="crm_customers", record_id=customer.id, action="create",
                operator_id=user.id, changed={"name": {"old": None, "new": customer.name}})
    db.commit()
    db.refresh(customer)
    # R14 埋点：客户新建
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(type="record_created", table="crm_customers", record_id=customer.id,
                              record=customer, semantic="created"))
    return customer, warning


def update_customer(db: Session, user: SysUser, customer_id: int, data: CustomerUpdate) -> CrmCustomer:
    ensure_can_write(user, "customers", "update", db=db)
    customer = _get_owned_customer(db, user, customer_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "customers", customer.owner_id)
    payload = data.model_dump(exclude_unset=True)
    ensure_dict_value(db, "customer_source", payload.get("source"))  # 黑盒 BUG-6
    ensure_dict_value(db, "industry", payload.get("industry"))
    _ensure_tags(db, "customer_profile", payload.get("profile_tags"))  # R10
    old = {k: getattr(customer, k) for k in payload}
    for k, v in payload.items():
        setattr(customer, k, v)
    customer.updated_by = user.id  # R11：记录最后修改人（管理员可见谁改的）
    from app.services.audit import diff_fields, write_audit

    changed = diff_fields(old, payload)
    if changed:
        write_audit(db, table_name="crm_customers", record_id=customer.id, action="update",
                    operator_id=user.id, changed=changed)
    db.commit()
    db.refresh(customer)
    return customer


def _contacts_of_customer(db: Session, user: SysUser, customer_id: int) -> list[CrmContact]:
    """R11：客户名下联系人 = 主归属 + 辅助归属（extra_customer_ids）。

    extra 归属用 Python 侧过滤（跨 MySQL/SQLite 兼容，不依赖 JSON_CONTAINS）；
    extra 非空的行量级小，先收窄再过滤。
    """
    primary = scoped_query(db, user, CrmContact).filter(CrmContact.customer_id == customer_id).all()
    primary_ids = {c.id for c in primary}
    candidates = (
        scoped_query(db, user, CrmContact)
        .filter(CrmContact.extra_customer_ids.isnot(None))
        .all()
    )
    extra = [c for c in candidates if customer_id in (c.extra_customer_ids or []) and c.id not in primary_ids]
    return primary + extra


def _enrich_contact_names(db: Session, rows: list[CrmContact]) -> None:
    """R11：联系人富化多归属客户名（{id: name}）。"""
    if not rows:
        return
    ids: set[int] = set()
    for r in rows:
        ids.add(r.customer_id)
        ids.update(r.extra_customer_ids or [])
    names = {c.id: c.name for c in db.query(CrmCustomer).filter(CrmCustomer.id.in_(ids)).all()}
    for r in rows:
        r.customer_names = {str(cid): names.get(cid) for cid in [r.customer_id, *(r.extra_customer_ids or [])]}  # type: ignore[attr-defined]


def _enrich_contact_extras(db: Session, rows: list[CrmContact], user: SysUser | None = None) -> None:
    """R13：创建人名 + 跟进统计（次数/最近一次）富化——联系人表「创建人」「跟进」列。

    跟进口径：该联系人出现在跟进记录的沟通对象里（contact_id 主对象或 contact_ids 多选）。
    R14：跟进模块整体关闭时不展示次数（与客户表同口径）。
    """
    if not rows:
        return
    uids = {r.created_by for r in rows if getattr(r, "created_by", None)}
    users = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(uids)).all()} if uids else {}
    ids = [r.id for r in rows]
    idset = set(ids)
    from app.services.perms import load_user_perms, read_scope

    acts = []
    if user is None or read_scope(load_user_perms(db, user), "activities") != "none":
        acts = (
            db.query(CrmActivity.contact_id, CrmActivity.contact_ids, CrmActivity.occurred_at)
            .filter(or_(CrmActivity.contact_id.in_(ids), CrmActivity.contact_ids.isnot(None)))
            .all()
        )
    stats: dict[int, list] = {}
    for cid_main, cids_arr, occ in acts:
        hits = (set() if cid_main is None else {cid_main} & idset) | (set(cids_arr or []) & idset)
        for hid in hits:
            stats.setdefault(hid, []).append(occ)
    for r in rows:
        occs = sorted(stats.get(r.id, []))
        r.created_by_name = users.get(getattr(r, "created_by", None))  # type: ignore[attr-defined]
        r.follow_count = len(occs)  # type: ignore[attr-defined]
        r.last_follow_at = occs[-1] if occs else None  # type: ignore[attr-defined]


def customer_360(db: Session, user: SysUser, customer_id: int) -> dict:
    """客户 360：联系人/机会/订单/交付/跟进时间线聚合。

    黑盒 SEC-02：ops 无机会模块授权，机会区块对 ops 返回空（scoped_query 已 403）。
    """
    customer = _get_owned_customer(db, user, customer_id)
    contacts = _contacts_of_customer(db, user, customer_id)
    # R14 修复：原按 role==ops 写死隐藏商机区块，管理员给运营开了商机权限也不生效；
    # 改为按权限引擎判定——无商机读权限（403）时区块留空，不拖垮整个 360。
    try:
        opportunities = (
            scoped_query(db, user, CrmOpportunity)
            .filter(CrmOpportunity.customer_id == customer_id)
            .order_by(CrmOpportunity.updated_at.desc())
            .all()
        )
    except ForbiddenError:
        opportunities = []
    try:
        orders = (
            scoped_query(db, user, CrmOrder)
            .filter(CrmOrder.customer_id == customer_id)
            .order_by(CrmOrder.order_date.desc())
            .all()
        )
    except ForbiddenError:
        orders = []  # 订单模块整体关闭时区块留空（与客户列表不显示订单数同口径）
    try:
        deliveries = (
            scoped_query(db, user, CrmDelivery)
            .filter(CrmDelivery.customer_id == customer_id)
            .order_by(CrmDelivery.deliver_date.desc())
            .all()
        )
    except ForbiddenError:
        deliveries = []
    # R14：跟进时间线与客户列表「N 次」同口径——能看客户即可看其跟进（客户已通过可见性校验）
    from app.services.activity_service import activities_of_customer

    try:
        activities = (
            activities_of_customer(db, user, customer_id)
            .order_by(CrmActivity.occurred_at.desc())
            .limit(100)
            .all()
        )
    except ForbiddenError:
        activities = []  # 跟进模块整体关闭时时间线留空，不拖垮客户 360
    # R11：联动栏富化——订单（产品明细/客户名/待收）、交付（阶段中文/提单人）、跟进（沟通对象名）
    from app.services.activity_service import attach_customer_names, attach_new_topics
    from app.services.delivery_service import _attach_names as _attach_delivery
    from app.services.order_service import _attach_names as _attach_order

    _attach_order(db, orders)
    _attach_delivery(db, deliveries)
    attach_customer_names(db, activities)
    attach_new_topics(db, user, activities, customer_id=customer_id)  # R16：时间线只显示本轮新增话题
    total_amount = sum(float(o.amount_after) for o in orders if o.pay_status == "paid")  # R19
    from app.utils.times import dump_row, iso_local

    # R11 Base 对齐：拓单人（owner）/建档人/最后修改人名称富化（Base 拓单人只读自动记录语义）
    user_ids = {customer.owner_id, customer.created_by} | ({customer.updated_by} if customer.updated_by else set())
    user_names = {u.id: u.name for u in db.query(SysUser).filter(SysUser.id.in_(user_ids)).all()}
    customer_dict = dump_row(customer)
    customer_dict["owner_name"] = user_names.get(customer.owner_id)
    customer_dict["created_by_name"] = user_names.get(customer.created_by)
    customer_dict["updated_by_name"] = user_names.get(customer.updated_by) if customer.updated_by else None

    return {
        "customer": customer_dict,
        "contacts": [dump_row(x) for x in contacts],
        "opportunities": [dump_row(x) for x in opportunities],
        "orders": [dump_row(x) for x in orders],
        "deliveries": [dump_row(x) for x in deliveries],
        "activities": [dump_row(x) for x in activities],
        "stats": {
            "total_amount": total_amount,
            "order_count": len(orders),
            "last_activity_at": iso_local(activities[0].occurred_at) if activities else None,
        },
    }


# ---- 联系人 ----


def _get_owned_contact(db: Session, user: SysUser, customer_id: int, contact_id: int) -> CrmContact:
    contact = (
        scoped_query(db, user, CrmContact)
        .filter(CrmContact.id == contact_id, CrmContact.customer_id == customer_id)
        .first()
    )
    if not contact:
        raise NotFoundError("联系人不存在")
    return contact


def list_contacts(db: Session, user: SysUser, customer_id: int) -> list[CrmContact]:
    _get_owned_customer(db, user, customer_id)
    rows = _contacts_of_customer(db, user, customer_id)
    _enrich_contact_names(db, rows)  # R13：列表/详情弹窗直接可读关联客户名
    _enrich_contact_extras(db, rows, user)  # R13：创建人 + 跟进统计
    return rows


def list_all_contacts(
    db: Session, user: SysUser, *, keyword: str | None = None, filters: str | None = None, page: int = 1, page_size: int = 20
) -> tuple[list[CrmContact], int]:
    """R11：独立联系人列表（拓单阶段一等页面）。

    可见性完全由 `contacts.read` 的数据范围决定（scoped_query 按所属客户的 owner 过滤）：
    all=全部客户下的联系人，self=仅本人客户，custom/team 按指定人员/团队客户的 owner。
    R14 修复：删除了 R13 遗留的 `role == "sales"` 强制过滤，否则管理员给销售开
    「查看全部联系人」也不会生效。
    """
    q = scoped_query(db, user, CrmContact)
    from app.services.filters import apply_filters

    q = apply_filters(q, CrmContact, filters, FILTER_WHITELISTS["contacts"])
    rows = q.all()
    if keyword:
        kw = keyword.strip().lower()
        # 搜索范围：姓名 + 关联公司名（主归属 + 辅助归属）
        cust_ids = {r.customer_id for r in rows} | {cid for r in rows for cid in (r.extra_customer_ids or [])}
        cust_names = {
            cid: (nm or "").lower()
            for cid, nm in db.query(CrmCustomer.id, CrmCustomer.name).filter(CrmCustomer.id.in_(cust_ids)).all()
        } if cust_ids else {}
        rows = [
            r for r in rows
            if kw in (r.name or "").lower()
            or kw in (r.phone or "").lower()
            or kw in (r.wechat or "").lower()
            or kw in cust_names.get(r.customer_id, "")
            or any(kw in cust_names.get(cid, "") for cid in (r.extra_customer_ids or []))
        ]
    rows.sort(key=lambda r: (r.customer_id, not r.is_primary, r.id))  # R11：同公司相邻分组
    total = len(rows)
    start = (page - 1) * page_size
    items = rows[start : start + page_size]
    _enrich_contact_names(db, items)
    _enrich_contact_extras(db, items, user)  # R13：创建人 + 跟进统计
    return items, total


def _demote_other_primaries(db: Session, customer_id: int, keep_id: int | None = None) -> None:
    """同一客户仅一个主联系人（黑盒 BUG-9）：新主联系人自动降级旧的。"""
    q = db.query(CrmContact).filter(
        CrmContact.customer_id == customer_id, CrmContact.is_primary.is_(True)
    )
    if keep_id is not None:
        q = q.filter(CrmContact.id != keep_id)
    q.update({"is_primary": False})


def _ensure_extra_customers(db: Session, user: SysUser, main_customer_id: int, extra_ids: list[int] | None) -> None:
    """R11：辅助归属客户必须存在、当前用户可见，且不含主归属自身。"""
    for cid in extra_ids or []:
        if cid == main_customer_id:
            raise BadRequestError("辅助归属不能包含主归属客户本身")
        if not scoped_query(db, user, CrmCustomer).filter(CrmCustomer.id == cid).first():
            raise NotFoundError(f"辅助归属客户 {cid} 不存在")


def create_contact(
    db: Session, user: SysUser, customer_id: int, data: ContactCreate
) -> CrmContact:
    ensure_can_write(user, "contacts", "create", db=db)  # R14 修正：原误用 customers.create
    _get_owned_customer(db, user, customer_id)
    payload = data.model_dump(exclude_unset=True)
    ensure_dict_value(db, "contact_role", payload.get("role"))  # 黑盒 BUG-6
    ensure_dict_value(db, "contact_dept", payload.get("dept"))  # R10
    _ensure_tags(db, "contact_profile", data.profile_tags)  # R10
    _ensure_extra_customers(db, user, customer_id, data.extra_customer_ids)  # R11
    if payload.get("is_primary"):
        _demote_other_primaries(db, customer_id)  # 黑盒 BUG-9
    contact = CrmContact(**payload, customer_id=customer_id, created_by=user.id)
    db.add(contact)
    db.commit()
    db.refresh(contact)
    return contact


def update_contact(
    db: Session, user: SysUser, customer_id: int, contact_id: int, data: ContactUpdate
) -> CrmContact:
    ensure_can_write(user, "contacts", "update", db=db)  # R14 修正：原误用 customers.update
    contact = _get_owned_contact(db, user, customer_id, contact_id)
    from app.services.perms import check_write_scope
    _cust = db.query(CrmCustomer).filter(CrmCustomer.id == contact.customer_id).first()
    check_write_scope(db, user, "contacts", _cust.owner_id if _cust else None, "update")
    payload = data.model_dump(exclude_unset=True)
    ensure_dict_value(db, "contact_role", payload.get("role"))  # 黑盒 BUG-6
    ensure_dict_value(db, "contact_dept", payload.get("dept"))  # R10
    _ensure_tags(db, "contact_profile", payload.get("profile_tags"))  # R10
    if "extra_customer_ids" in payload:
        _ensure_extra_customers(db, user, customer_id, payload.get("extra_customer_ids"))  # R11
    if payload.get("is_primary"):
        _demote_other_primaries(db, customer_id, keep_id=contact_id)  # 黑盒 BUG-9
    for k, v in payload.items():
        setattr(contact, k, v)
    db.commit()
    db.refresh(contact)
    return contact


def delete_contact(db: Session, user: SysUser, customer_id: int, contact_id: int) -> None:
    ensure_can_write(user, "contacts", "delete", db=db)  # R14 修正：误用 customers.delete
    contact = _get_owned_contact(db, user, customer_id, contact_id)
    from app.services.perms import check_write_scope
    _cust = db.query(CrmCustomer).filter(CrmCustomer.id == contact.customer_id).first()
    check_write_scope(db, user, "contacts", _cust.owner_id if _cust else None, "delete")
    if contact.is_primary:
        raise BadRequestError("主联系人不可删除，请先指定其他主联系人")  # 黑盒 BUG-8
    # 删除需无关联机会/订单（03 §3.4）
    opp_count = (
        db.query(func.count(CrmOpportunity.id)).filter(CrmOpportunity.contact_id == contact_id).scalar() or 0
    )
    order_count = db.query(func.count(CrmOrder.id)).filter(CrmOrder.contact_id == contact_id).scalar() or 0
    if opp_count or order_count:
        raise BadRequestError("该联系人存在关联机会/订单，不可删除")
    db.delete(contact)
    db.commit()


def transfer_owner(
    db: Session, user: SysUser, customer_id: int, new_owner_id: int, with_related: bool = True
) -> CrmCustomer:
    """转移 owner（R14：按 customers.transfer 权限点判定，03 §3.4）。可连带转移其下机会/订单归属。"""
    # R14 修复：原为 user.role not in ("admin","manager") 硬编码，导致管理员给销售开
    # customers.transfer 后前端显示「转移」按钮、点下去仍 403；主管若被关掉该权限点也拦不住。
    ensure_can_write(user, "customers", "transfer", db=db)
    customer = _get_owned_customer(db, user, customer_id)
    from app.services.perms import check_write_scope
    check_write_scope(db, user, "customers", customer.owner_id, "transfer")
    target = (
        db.query(SysUser).filter(SysUser.id == new_owner_id, SysUser.is_active.is_(True)).first()
    )
    if not target:
        raise NotFoundError("目标用户不存在或已停用")

    old_owner = customer.owner_id
    customer.owner_id = new_owner_id

    if with_related:
        db.query(CrmOpportunity).filter(
            CrmOpportunity.customer_id == customer_id, CrmOpportunity.status == "open"
        ).update({"owner_id": new_owner_id})
        # R19：原按 status in (draft, pending_pay) 判"未成交单"，改看未收款
        db.query(CrmOrder).filter(
            CrmOrder.customer_id == customer_id, CrmOrder.pay_status == "unpaid"
        ).update({"owner_id": new_owner_id})

    from app.services.audit import write_audit

    write_audit(
        db,
        table_name="crm_customers",
        record_id=customer_id,
        action="assign",
        operator_id=user.id,
        changed={"owner_id": {"old": old_owner, "new": new_owner_id}},
    )
    db.commit()
    db.refresh(customer)
    # R14 埋点：客户转移（field_changed owner_id，幂等键含新归属人）
    from app.automation.event_bus import DomainEvent, emit_safe

    emit_safe(db, DomainEvent(
        type="field_changed", table="crm_customers", record_id=customer_id,
        changed_field="owner_id", old_value=old_owner, new_value=new_owner_id,
        record=customer, semantic=f"owner{new_owner_id}",
    ))
    return customer
