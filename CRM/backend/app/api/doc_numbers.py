"""编号规则端点（03 §3.7，admin）。"""

from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.api.deps import require_admin
from app.db.session import get_db
from app.models.sys import SysUser
from app.schemas.doc_number import DocNumberRuleUpdate
from app.services import doc_number_service

router = APIRouter(prefix="/doc-number-rules", tags=["doc-number-rules"])


@router.get("/{doc_type}")
def get_rule(
    doc_type: str,
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    """查看规则 + 下一个编号示例（黑盒 BUG-16：文档标注 admin，读同样收紧）。"""
    return doc_number_service.rule_with_sample(db, doc_type)


@router.put("/{doc_type}")
def update_rule(
    doc_type: str,
    data: DocNumberRuleUpdate,
    operator: SysUser = Depends(require_admin),
    db: Session = Depends(get_db),
):
    return doc_number_service.update_rule(operator, db, doc_type, data)
