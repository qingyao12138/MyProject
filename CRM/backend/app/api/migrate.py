"""飞书全量迁移端点（P5）。"""

from fastapi import APIRouter, Depends, File, Query, UploadFile
from sqlalchemy.orm import Session

from app.api.deps import read_upload, require_admin
from app.db.session import get_db
from app.models.sys import SysUser
from app.services import feishu_migrate

router = APIRouter(prefix="/migrate", tags=["migrate"])


@router.post("/feishu")
async def migrate_feishu(
    file: UploadFile = File(...),
    confirm: bool = Query(False, description="false=预览，true=确认入库"),
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    content = await read_upload(file)
    if not confirm:
        return feishu_migrate.preview_pack(content)
    return {"imported": feishu_migrate.import_pack(db, operator, content)}
