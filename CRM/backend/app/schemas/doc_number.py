"""编号规则模型。"""

from pydantic import BaseModel, Field


class DocNumberRuleOut(BaseModel):
    id: int
    doc_type: str
    prefix: str
    date_format: str
    seq_start: int
    current_seq: int
    reset_rule: str
    enabled: bool
    remark: str | None

    model_config = {"from_attributes": True}


class DocNumberRuleUpdate(BaseModel):
    prefix: str | None = Field(default=None, min_length=1, max_length=10)
    date_format: str | None = Field(default=None, max_length=20)
    seq_start: int | None = Field(default=None, ge=1)
    reset_rule: str | None = Field(default=None, pattern="^(none|year|month|day)$")
    enabled: bool | None = None
    remark: str | None = Field(default=None, max_length=200)
