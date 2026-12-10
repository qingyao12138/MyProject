"""动作模板 service（04 §2.10，P4）：CRUD + 套用到跟进（use_count +1）。"""

from sqlalchemy.orm import Session

from app.core.errors import NotFoundError
from app.models.sys import SysUser
from app.models.template import CrmActionTemplate
from app.services.scoping import ensure_can_write


def list_templates(db: Session, *, only_active: bool = True) -> list[CrmActionTemplate]:
    q = db.query(CrmActionTemplate)
    if only_active:
        q = q.filter(CrmActionTemplate.is_active.is_(True))
    return q.order_by(CrmActionTemplate.id).all()


def create_template(db: Session, user: SysUser, payload: dict) -> CrmActionTemplate:
    ensure_can_write(user, "products", db=db)  # 运营支撑类写权限：admin/ops
    tpl = CrmActionTemplate(
        name=payload.get("name") or "未命名动作",
        atype=payload.get("atype"),
        applicable_stage=payload.get("applicable_stage"),
        content_template=payload.get("content_template") or "",
        channels=payload.get("channels"),
        trigger_cond=payload.get("trigger_cond"),
        owner_id=user.id,
        is_active=True,
    )
    db.add(tpl)
    db.commit()
    db.refresh(tpl)
    return tpl


def update_template(db: Session, user: SysUser, template_id: int, payload: dict) -> CrmActionTemplate:
    ensure_can_write(user, "products", "update", db=db)
    tpl = db.query(CrmActionTemplate).filter(CrmActionTemplate.id == template_id).first()
    if not tpl:
        raise NotFoundError("动作模板不存在")
    for k in ("name", "atype", "applicable_stage", "content_template", "channels", "trigger_cond", "is_active"):
        if k in payload and payload[k] is not None:
            setattr(tpl, k, payload[k])
    db.commit()
    db.refresh(tpl)
    return tpl


def bump_use_count(db: Session, template_id: int) -> None:
    """套用模板记跟进后 use_count +1（P4 验收第 3 条）。"""
    db.query(CrmActionTemplate).filter(CrmActionTemplate.id == template_id).update(
        {CrmActionTemplate.use_count: CrmActionTemplate.use_count + 1}
    )
