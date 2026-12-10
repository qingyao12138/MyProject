"""独立联系人列表（R11 拓单阶段一等页面，Base 联系人表对齐）。"""

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, get_db
from app.models.sys import SysUser
from app.schemas.common import Page
from app.schemas.customer import ContactCreate, ContactCreateWithCustomer, ContactOut
from app.services.customer_service import create_contact as create_contact_svc, list_all_contacts

router = APIRouter(prefix="/contacts", tags=["contacts"])


@router.post("", response_model=ContactOut)
def create_contact(
    data: ContactCreateWithCustomer,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    """R13：独立新建联系人（表单带关联客户选择）。"""
    inner = ContactCreate(**data.model_dump(exclude={"customer_id"}))
    return create_contact_svc(db, user, data.customer_id, inner)


@router.get("", response_model=Page[ContactOut])
def list_contacts(
    filters: str | None = Query(default=None, max_length=4000),
    keyword: str | None = Query(default=None, max_length=64),
    page: int = Query(default=1, ge=1),
    page_size: int = Query(default=20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    items, total = list_all_contacts(db, user, keyword=keyword, filters=filters, page=page, page_size=page_size)
    return {"items": [ContactOut.model_validate(i) for i in items], "total": total, "page": page, "page_size": page_size}
