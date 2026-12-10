"""产品与订单端点（03 §3.6）。状态变更是显式动作端点。"""

from datetime import date

from fastapi import APIRouter, Depends, File, Query, UploadFile
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.common import Page
from app.schemas.product import (
    OrderCreate,
    OrderOut,
    OrderUpdate,
    PayRequest,
    ProductCreate,
    ProductOut,
    ProductUpdate,
)
from app.services import order_service, product_service

router = APIRouter(tags=["products-orders"])


# ---- 产品 ----

@router.get("/products", response_model=Page[ProductOut])
def list_products(
    keyword: str | None = None,
    ptype: str | None = None,
    status: str | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
    filters: str | None = Query(default=None, max_length=4000),
):
    items, total = product_service.list_products(
        db, user, filters=filters, keyword=keyword, ptype=ptype, status=status, page=page, page_size=page_size
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.post("/products", response_model=ProductOut)
def create_product(
    data: ProductCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return product_service.create_product(db, user, data)


# R14：产品 CSV 导入端点已移除（前端从未提供入口的死功能）；权限点 products.import 同步下线。

@router.get("/products/{product_id}", response_model=ProductOut)
def get_product(
    product_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return product_service.get_product(db, user, product_id)


@router.patch("/products/{product_id}", response_model=ProductOut)
def update_product(
    product_id: int,
    data: ProductUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return product_service.update_product(db, user, product_id, data)


# ---- 订单 ----

@router.get("/orders", response_model=Page[OrderOut])
def list_orders(
    pay_status: str | None = None,
    customer_id: int | None = None,
    date_from: date | None = None,
    date_to: date | None = None,
    keyword: str | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
    filters: str | None = Query(default=None, max_length=4000),
):
    items, total = order_service.list_orders(
        db, user, filters=filters, pay_status=pay_status, customer_id=customer_id,
        date_from=date_from, date_to=date_to, keyword=keyword, page=page, page_size=page_size,
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.post("/orders", response_model=OrderOut)
def create_order(
    data: OrderCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """创建订单（服务端自动取号；R19 起不再有草稿状态，建单即「未收款」）。"""
    return order_service.create_order(db, user, data)


@router.get("/orders/{order_id}", response_model=OrderOut)
def get_order(
    order_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return order_service._get_owned(db, user, order_id)


@router.patch("/orders/{order_id}", response_model=OrderOut)
def update_order(
    order_id: int,
    data: OrderUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return order_service.update_order(db, user, order_id, data)


@router.post("/orders/{order_id}/pay")
def pay_order(
    order_id: int,
    data: PayRequest,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """标记支付（R19：一次性置为已收款，不可回退；响应带回生成的 delivery）。"""
    result = order_service.pay_order(db, user, order_id, data)
    from app.utils.times import dump_row

    runs = [
        {**r, "result": r.get("result")} if not isinstance(r.get("result"), dict) else r
        for r in result["automation_runs"]
    ]
    return {
        "order": dump_row(result["order"]),
        "delivery": dump_row(result["delivery"]) if result.get("delivery") else None,
        "automation_runs": runs,
    }


@router.post("/orders/{order_id}/to-delivery")
def order_to_delivery(
    order_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """R13 手动转交付：为订单创建交付单（幂等拒绝，已有交付则 409）。"""
    delivery = order_service.to_delivery(db, user, order_id)
    return {"delivery_no": delivery.delivery_no, "id": delivery.id, "status": delivery.status}


@router.post("/orders/{order_id}/contract", response_model=OrderOut)
async def upload_order_contract(
    order_id: int,
    file: UploadFile = File(...),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """R13 合同附件上传（覆盖式，≤MAX_UPLOAD_MB）。"""
    from app.core.config import get_settings

    settings = get_settings()
    content = await file.read()
    if len(content) > settings.MAX_UPLOAD_MB * 1024 * 1024:
        from fastapi import HTTPException

        raise HTTPException(413, f"文件超过 {settings.MAX_UPLOAD_MB}MB 上限")
    return order_service.upload_contract(db, user, order_id, file.filename or "contract", content)
