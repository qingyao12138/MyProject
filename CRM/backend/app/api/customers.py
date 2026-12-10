"""客户与联系人端点（03 §3.4）。"""

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.common import OkResponse, Page
from app.schemas.customer import (
    ContactCreate,
    ContactOut,
    ContactUpdate,
    CustomerCreate,
    CustomerListItem,
    CustomerOut,
    CustomerUpdate,
    TransferRequest,
)
from app.services import customer_service

router = APIRouter(prefix="/customers", tags=["customers"])


@router.get("", response_model=Page[CustomerListItem])
def list_customers(
    grade: str | None = None,
    status: str | None = None,
    industry: str | None = None,
    keyword: str | None = None,
    owner_id: int | None = None,
    customer_type: str | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
    filters: str | None = Query(default=None, max_length=4000),
):
    items, total = customer_service.list_customers(
        db, user, filters=filters, grade=grade, status=status, industry=industry, keyword=keyword,
        owner_id=owner_id, customer_type=customer_type,
        page=page, page_size=page_size,
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.post("")
def create_customer(
    data: CustomerCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """创建（查重命中时响应 warning 字段，不阻断）。"""
    customer, warning = customer_service.create_customer(db, user, data)
    return {"item": CustomerOut.model_validate(customer), "warning": warning}


@router.get("/{customer_id}", response_model=CustomerOut)
def get_customer(
    customer_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return customer_service._get_owned_customer(db, user, customer_id)


@router.patch("/{customer_id}", response_model=CustomerOut)
def update_customer(
    customer_id: int,
    data: CustomerUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return customer_service.update_customer(db, user, customer_id, data)


@router.get("/{customer_id}/360")
def customer_360(
    customer_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return customer_service.customer_360(db, user, customer_id)


@router.post("/{customer_id}/transfer", response_model=CustomerOut)
def transfer_customer(
    customer_id: int,
    data: TransferRequest,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """转移 owner（manager/admin，可连带机会/订单归属）。"""
    return customer_service.transfer_owner(db, user, customer_id, data.new_owner_id, data.with_related)


@router.get("/{customer_id}/contacts", response_model=list[ContactOut])
def list_contacts(
    customer_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return customer_service.list_contacts(db, user, customer_id)


@router.post("/{customer_id}/contacts", response_model=ContactOut)
def create_contact(
    customer_id: int,
    data: ContactCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return customer_service.create_contact(db, user, customer_id, data)


@router.patch("/{customer_id}/contacts/{contact_id}", response_model=ContactOut)
def update_contact(
    customer_id: int,
    contact_id: int,
    data: ContactUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return customer_service.update_contact(db, user, customer_id, contact_id, data)


@router.delete("/{customer_id}/contacts/{contact_id}", response_model=OkResponse)
def delete_contact(
    customer_id: int,
    contact_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    customer_service.delete_contact(db, user, customer_id, contact_id)
    return OkResponse()
