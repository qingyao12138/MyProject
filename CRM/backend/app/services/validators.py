"""字典取值校验（黑盒测试 BUG-6）+ 联系方式格式校验（黑盒 LEAD-01/CUST-01）。"""

import re

from sqlalchemy.orm import Session

from app.core.errors import BadRequestError
from app.models.sys import SysDictOption

# 手机号 / 座机（含区号与分机） / 400-800 号码
PHONE_RE = re.compile(
    r"^(?:1[3-9]\d{9}"  # 手机号
    r"|0\d{2,3}-?\d{7,8}(-\d{1,5})?"  # 座机：区号-号码-分机
    r"|[48]00-?\d{3,4}-?\d{3,4})$"  # 400/800 客服号
)


def validate_phone(value: str | None) -> str | None:
    """电话格式校验（黑盒 LEAD-01/CUST-01）：空值放行，非空必须匹配手机/座机/400 格式。"""
    if value is None or value.strip() == "":
        return value
    v = value.strip()
    if not PHONE_RE.match(v):
        raise ValueError("电话格式不正确（支持手机号、座机（可含分机）、400/800 号码）")
    return v


def ensure_dict_value(db: Session, dict_type: str, value: str | None) -> None:
    """value 非空时必须存在于该字典（is_active=1）。空值放行（字段可空）。"""
    if value is None or value == "":
        return
    ok = (
        db.query(SysDictOption)
        .filter(
            SysDictOption.dict_type == dict_type,
            SysDictOption.value == value,
            SysDictOption.is_active.is_(True),
        )
        .first()
    )
    if not ok:
        raise BadRequestError(f"取值「{value}」不在字典 {dict_type} 中")


def normalize_dict_value(db: Session, dict_type: str, raw: str | None) -> tuple[str | None, str | None]:
    """导入用：中文显示值/英文存储值都认，统一归一为存储值（黑盒 BUG-01）。

    返回 (存储值, 错误信息)。空值放行；无法识别时给出可读错误（黑盒 BUG-02）。
    """
    if raw is None or str(raw).strip() == "":
        return None, None
    raw = str(raw).strip()
    opts = (
        db.query(SysDictOption)
        .filter(SysDictOption.dict_type == dict_type, SysDictOption.is_active.is_(True))
        .all()
    )
    if not opts:
        return raw, None  # 字典未初始化不拦
    for o in opts:
        if o.value == raw:
            return o.value, None
    for o in opts:
        if o.label == raw:
            return o.value, None
    labels = "、".join(f"{o.label}({o.value})" for o in opts[:6])
    return None, f"来源/取值「{raw}」不合法，可用：{labels}"
