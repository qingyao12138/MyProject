"""产品库 service（P2）。写权限 admin/ops；全员可读（供下单选择）。"""

from sqlalchemy import or_
from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, DuplicateError, NotFoundError
from app.models.product import CrmProduct
from app.models.sys import SysUser
from app.schemas.product import ProductCreate, ProductUpdate
from app.services.scoping import ensure_can_write, scoped_query


def _ensure_can_write(user: SysUser, action: str = "create", db: Session | None = None) -> None:
    # R13：统一走权限点（模板下 admin/ops 可写、sales 只读，与原角色判定一致）
    # R14：传入 db，避免惰性另开 SessionLocal（多连接 + 测试环境读到另一个库）
    ensure_can_write(user, "products", action, db=db)


def list_products(
    db: Session,
    user: SysUser,
    *,
    filters: str | None = None,
    keyword: str | None = None,
    ptype: str | None = None,
    status: str | None = None,
    page: int = 1,
    page_size: int = 20,
) -> tuple[list[CrmProduct], int]:
    q = scoped_query(db, user, CrmProduct)
    from app.services.filters import apply_filters, FILTER_WHITELISTS

    q = apply_filters(q, CrmProduct, filters, FILTER_WHITELISTS["products"])
    if keyword:
        like = f"%{keyword}%"
        q = q.filter(or_(CrmProduct.name.like(like), CrmProduct.code.like(like)))
    if ptype:
        q = q.filter(CrmProduct.ptype == ptype)
    if status:
        q = q.filter(CrmProduct.status == status)
    total = q.count()
    items = q.order_by(CrmProduct.id).offset((page - 1) * page_size).limit(page_size).all()
    _attach_extras(db, items, user)
    return items, total


def _attach_extras(db: Session, products: list[CrmProduct], user: SysUser) -> None:
    """R13：创建人 + 关联订单富化（订单含主产品与多产品明细）。

    R14-B：订单按「订单」模块生效范围过滤——产品表上的订单号必须与点开后的订单详情同口径，
    否则销售会看到别人订单的编号、点开却 404。
    """
    from app.core.errors import ForbiddenError
    from app.models.order import CrmOrder, CrmOrderProduct

    if not products:
        return
    pids = {p.id for p in products}
    details = db.query(CrmOrderProduct).filter(CrmOrderProduct.product_id.in_(pids)).all()
    order_ids: set[int] = {d.order_id for d in details}
    # 主产品关联的订单也计入
    main_orders = db.query(CrmOrder).filter(CrmOrder.product_id.in_(pids)).all()
    order_ids.update(o.id for o in main_orders)
    try:
        visible = {
            o.id: o
            for o in scoped_query(db, user, CrmOrder).filter(CrmOrder.id.in_(order_ids)).all()
        } if order_ids else {}
    except ForbiddenError:
        visible = {}  # 订单模块整体关闭：产品表不展示订单号
    uid_by_pid: dict[int, list[int]] = {}
    for d in details:
        uid_by_pid.setdefault(d.product_id, []).append(d.order_id)
    for o in main_orders:
        uid_by_pid.setdefault(o.product_id, []).append(o.id)
    for p in products:
        ids = list(dict.fromkeys(uid_by_pid.get(p.id, [])))
        p.order_ids = [i for i in ids if i in visible]  # type: ignore[attr-defined]
        p.order_nos = [visible[i].order_no for i in p.order_ids]  # type: ignore[attr-defined]


def get_product(db: Session, user: SysUser, product_id: int) -> CrmProduct:
    product = scoped_query(db, user, CrmProduct).filter(CrmProduct.id == product_id).first()
    if not product:
        raise NotFoundError("产品不存在")
    return product


def create_product(db: Session, user: SysUser, data: ProductCreate) -> CrmProduct:
    _ensure_can_write(user, "create", db=db)
    if db.query(CrmProduct).filter(CrmProduct.code == data.code).first():
        raise DuplicateError("产品编号已存在")
    product = CrmProduct(**data.model_dump())
    db.add(product)
    db.flush()
    from app.services.audit import write_audit

    write_audit(db, table_name="crm_products", record_id=product.id, action="create",
                operator_id=user.id, changed={"code": {"old": None, "new": product.code}})
    db.commit()
    db.refresh(product)
    return product


def update_product(db: Session, user: SysUser, product_id: int, data: ProductUpdate) -> CrmProduct:
    _ensure_can_write(user, "update", db=db)  # R14 修正：原默认成 create，关「编辑」也能改产品
    product = db.query(CrmProduct).filter(CrmProduct.id == product_id).first()
    if not product:
        raise NotFoundError("产品不存在")
    payload = data.model_dump(exclude_unset=True)
    if "code" in payload and payload["code"] != product.code:
        if db.query(CrmProduct).filter(CrmProduct.code == payload["code"]).first():
            raise DuplicateError("产品编号已存在")
    # 黑盒 PROD-01：部分更新时与现值合并后判断价格倒挂
    merged_sale = payload.get("sale_price", product.sale_price)
    merged_cost = payload.get("cost_price", product.cost_price)
    if merged_cost > 0 and merged_sale < merged_cost:
        raise BadRequestError("销售价不能低于成本价（价格倒挂），请修正后再保存")
    old = {k: getattr(product, k) for k in payload}
    for k, v in payload.items():
        setattr(product, k, v)
    from app.services.audit import diff_fields, write_audit

    changed = diff_fields(old, payload)
    if changed:
        write_audit(db, table_name="crm_products", record_id=product.id, action="update",
                    operator_id=user.id, changed=changed)
    db.commit()
    db.refresh(product)
    return product
