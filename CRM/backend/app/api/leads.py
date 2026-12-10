"""线索端点（03 §3.3）。"""

from fastapi import APIRouter, Depends, File, Query, UploadFile
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, read_upload, require_roles
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.common import Page
from app.schemas.lead import (
    ConvertPreview,
    LeadAssign,
    LeadConvertRequest,
    LeadConvertResponse,
    LeadCreate,
    LeadInvalidate,
    LeadOut,
    LeadUpdate,
)
from app.services import import_service, lead_service

router = APIRouter(prefix="/leads", tags=["leads"])

# 黑盒 SEC-01/SEC-03：线索写操作仅限 admin/manager/sales；依赖先于请求体校验执行，
# 无权角色即使参数不全也先收到 403（先鉴权、后参数校验）。
LEAD_WRITE_ROLES = ("admin", "manager", "sales")
LEAD_WRITE = require_roles(*LEAD_WRITE_ROLES, action="维护销售线索")


@router.post("/import", dependencies=[Depends(LEAD_WRITE)])
async def import_leads(
    file: UploadFile = File(...),
    confirm: bool = Query(True, description="false=仅预览对错行，true=确认入库"),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    content = await read_upload(file)
    if not confirm:
        return import_service.preview_leads(db, content, file.filename or "")
    return import_service.import_leads(db, user, content, file.filename or "")


@router.get("", response_model=Page[LeadOut])
def list_leads(
    status: str | None = None,
    source: str | None = None,
    keyword: str | None = None,
    owner_id: int | None = None,
    page: int = Query(1, ge=1),
    page_size: int = Query(20, ge=1, le=100),
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
    filters: str | None = Query(default=None, max_length=4000),
):
    items, total = lead_service.list_leads(
        db, user, filters=filters, status=status, source=source, keyword=keyword,
        owner_id=owner_id, page=page, page_size=page_size,
    )
    return Page(items=items, total=total, page=page, page_size=page_size)


@router.post("", response_model=LeadOut, dependencies=[Depends(LEAD_WRITE)])
def create_lead(
    data: LeadCreate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.create_lead(db, user, data)


@router.get("/{lead_id}", response_model=LeadOut)
def get_lead(
    lead_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.get_lead(db, user, lead_id)


@router.patch(
    "/{lead_id}",
    response_model=LeadOut,
    dependencies=[Depends(LEAD_WRITE)],
)
def update_lead(
    lead_id: int,
    data: LeadUpdate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.update_lead(db, user, lead_id, data)


@router.post(
    "/{lead_id}/assign",
    response_model=LeadOut,
    dependencies=[Depends(require_roles("admin", "manager", action="分配线索"))],
)
def assign_lead(
    lead_id: int,
    data: LeadAssign,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.assign_lead(db, user, lead_id, data)


@router.get("/{lead_id}/convert-preview", response_model=ConvertPreview)
def convert_preview(
    lead_id: int,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.convert_preview(db, user, lead_id)


@router.post(
    "/{lead_id}/convert",
    response_model=LeadConvertResponse,
    dependencies=[Depends(LEAD_WRITE)],
)
def convert_lead(
    lead_id: int,
    data: LeadConvertRequest,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.convert_lead(db, user, lead_id, data)


@router.post(
    "/{lead_id}/invalidate",
    response_model=LeadOut,
    dependencies=[Depends(LEAD_WRITE)],
)
def invalidate_lead(
    lead_id: int,
    data: LeadInvalidate,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    return lead_service.invalidate_lead(db, user, lead_id, data)
