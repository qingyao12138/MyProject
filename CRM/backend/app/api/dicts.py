"""字典端点（03 §3.7）。

R16-16：文件名原为 dashboard.py（历史遗留，名字像"工作台"，内容其实全是字典增删改查），
工作台功能已下线，这里更名为 dicts.py，避免继续误导。
"""

from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, require_admin
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.dict import DictOptionCreate, DictOptionOut, DictOptionUpdate
from app.services import dict_service

router = APIRouter(tags=["dicts"])


@router.get("/dicts")
def list_dicts(
    dict_type: str | None = None,
    user: SysUser = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    if dict_type:
        return [{"value": o.value, "label": o.label, "sort": o.sort}
                for o in dict_service.list_options(db, dict_type)]
    return dict_service.group_by_type(db)


@router.get("/dicts/all")
def list_dicts_all(
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    """admin：全量选项（含停用、带 id），字典管理页用。"""
    return [
        {
            "id": o.id,
            "dict_type": o.dict_type,
            "value": o.value,
            "label": o.label,
            "sort": o.sort,
            "is_active": o.is_active,
        }
        for o in dict_service.list_options(db, only_active=False)
    ]


@router.post("/dicts", response_model=DictOptionOut)
def create_dict(
    data: DictOptionCreate,
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    return dict_service.create_option(operator, db, data)


@router.patch("/dicts/{option_id}", response_model=DictOptionOut)
def update_dict(
    option_id: int,
    data: DictOptionUpdate,
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    return dict_service.update_option(operator, db, option_id, data)


@router.delete("/dicts/{option_id}")
def delete_dict(
    option_id: int,
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    """删除字典选项（黑盒 DICT-01：清理测试残留），仅 admin。"""
    dict_service.delete_option(operator, db, option_id)
    return {"ok": True}
