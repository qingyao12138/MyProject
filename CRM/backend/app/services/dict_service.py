"""字典选项 service。字典管理页在 P2，P1 先提供读端点 + 种子。"""

from sqlalchemy.orm import Session

from app.core.errors import DuplicateError, ForbiddenError, NotFoundError
from app.models.sys import SysDictOption, SysUser
from app.schemas.dict import DictOptionCreate, DictOptionUpdate
from app.services.scoping import ROLE_ADMIN


def list_options(db: Session, dict_type: str | None = None, only_active: bool = True) -> list[SysDictOption]:
    q = db.query(SysDictOption)
    if dict_type:
        q = q.filter(SysDictOption.dict_type == dict_type)
    if only_active:
        q = q.filter(SysDictOption.is_active.is_(True))
    return q.order_by(SysDictOption.dict_type, SysDictOption.sort, SysDictOption.id).all()


def group_by_type(db: Session) -> dict[str, list[dict]]:
    result: dict[str, list[dict]] = {}
    for opt in list_options(db):
        result.setdefault(opt.dict_type, []).append(
            {"value": opt.value, "label": opt.label, "sort": opt.sort}
        )
    return result


def get_dict_map(db: Session, dict_type: str) -> dict[str, str]:
    """{value: label} 映射（R10 Base 对齐：交付阶段等富化展示用）。"""
    return {o.value: o.label for o in list_options(db, dict_type)}


def create_option(operator: SysUser, db: Session, data: DictOptionCreate) -> SysDictOption:
    if operator.role != ROLE_ADMIN:
        raise ForbiddenError("无权操作字典")  # 越权不暴露存在性
    exists = (
        db.query(SysDictOption)
        .filter(SysDictOption.dict_type == data.dict_type, SysDictOption.value == data.value)
        .first()
    )
    if exists:
        raise DuplicateError("字典值已存在")
    opt = SysDictOption(**data.model_dump())
    db.add(opt)
    db.flush()
    from app.services.audit import write_audit

    write_audit(db, table_name="sys_dict_options", record_id=opt.id, action="create",
                operator_id=operator.id,
                changed={"value": {"old": None, "new": f"{opt.dict_type}:{opt.value}"}})
    db.commit()
    db.refresh(opt)
    return opt


def update_option(operator: SysUser, db: Session, option_id: int, data: DictOptionUpdate) -> SysDictOption:
    if operator.role != ROLE_ADMIN:
        raise ForbiddenError("无权操作字典")
    opt = db.query(SysDictOption).filter(SysDictOption.id == option_id).first()
    if not opt:
        raise NotFoundError("字典选项不存在")
    payload = data.model_dump(exclude_unset=True)
    old = {k: getattr(opt, k) for k in payload}
    for k, v in payload.items():
        setattr(opt, k, v)
    from app.services.audit import diff_fields, write_audit

    changed = diff_fields(old, payload)
    if changed:
        write_audit(db, table_name="sys_dict_options", record_id=opt.id, action="update",
                    operator_id=operator.id, changed=changed)
    db.commit()
    db.refresh(opt)
    return opt


def delete_option(operator: SysUser, db: Session, option_id: int) -> None:
    """删除字典选项（黑盒 DICT-01：提供测试残留等脏数据的界面清理入口，仅 admin）。"""
    if operator.role != ROLE_ADMIN:
        raise ForbiddenError("无权操作字典")
    opt = db.query(SysDictOption).filter(SysDictOption.id == option_id).first()
    if not opt:
        raise NotFoundError("字典选项不存在")
    from app.services.audit import write_audit

    write_audit(db, table_name="sys_dict_options", record_id=opt.id, action="delete",
                operator_id=operator.id,
                changed={"value": {"old": f"{opt.dict_type}:{opt.value}", "new": None}})
    db.delete(opt)
    db.commit()
