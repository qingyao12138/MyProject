"""编号规则管理（admin，03 §3.7）。"""

from datetime import date

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError, ForbiddenError, NotFoundError
from app.models.sys import SysUser
from app.models.template import CrmDocNumberRule
from app.schemas.doc_number import DocNumberRuleOut, DocNumberRuleUpdate
from app.services.numbering import _period_of, preview_doc_no
from app.services.scoping import ROLE_ADMIN


def get_rule(db: Session, doc_type: str) -> CrmDocNumberRule:
    rule = db.query(CrmDocNumberRule).filter(CrmDocNumberRule.doc_type == doc_type).first()
    if not rule:
        raise NotFoundError("编号规则不存在")
    return rule


def rule_with_sample(db: Session, doc_type: str) -> dict:
    rule = get_rule(db, doc_type)
    out = DocNumberRuleOut.model_validate(rule).model_dump()
    out["sample"] = preview_doc_no(db, doc_type)  # 保存前预览示例号（04 §2.10）
    return out


def update_rule(
    operator: SysUser, db: Session, doc_type: str, data: DocNumberRuleUpdate
) -> dict:
    if operator.role != ROLE_ADMIN:
        raise ForbiddenError("无权操作编号规则")
    rule = get_rule(db, doc_type)
    payload = data.model_dump(exclude_unset=True)
    if "reset_rule" in payload and payload["reset_rule"] not in ("none", "year", "month", "day"):
        raise BadRequestError("重置规则取值非法")
    for k, v in payload.items():
        if k in ("current_seq", "current_period"):
            continue  # 计数器只由取号逻辑维护
        setattr(rule, k, v)
    # 切换重置规则：同步周期标记但保留流水号——避免与已开单据重号；
    # 到下一真实周期时照常归零（验收第 2 条「次日归 1」不受影响）。
    if "reset_rule" in payload:
        rule.current_period = _period_of(date.today(), rule.reset_rule)
    db.commit()
    return rule_with_sample(db, doc_type)
