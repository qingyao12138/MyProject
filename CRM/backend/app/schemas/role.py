"""R15 角色模板请求/响应模型。"""

from pydantic import BaseModel, Field

ROLE_CODE_PATTERN = r"^[a-z][a-z0-9_]{1,29}$"


class RoleOut(BaseModel):
    id: int
    code: str
    name: str
    description: str | None = None
    is_builtin: bool
    is_locked: bool
    is_active: bool
    sort: int
    user_count: int = 0

    model_config = {"from_attributes": True}


class RoleCreate(BaseModel):
    name: str = Field(min_length=1, max_length=50)
    # 不传则后端生成（role1/role2…）；传了必须是小写字母开头的标识
    code: str | None = Field(default=None, pattern=ROLE_CODE_PATTERN)
    description: str | None = Field(default=None, max_length=200)
    copy_from: str | None = None  # 复制来源角色 code，默认 sales


class RoleUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=50)
    description: str | None = None
    is_active: bool | None = None
    sort: int | None = None
