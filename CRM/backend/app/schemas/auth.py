"""认证与用户相关请求/响应模型。"""


from app.schemas.common import LocalDateTime
from pydantic import BaseModel, Field, field_validator


class LoginRequest(BaseModel):
    username: str
    password: str


class TokenPair(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"


class RefreshRequest(BaseModel):
    refresh_token: str


def _check_password_strength(v: str) -> str:
    """弱口令拦截（黑盒 BUG-15）：≥8 位且至少两类字符，拒绝纯重复/纯数字。"""
    if v.strip() != v:
        raise ValueError("密码不能包含首尾空白")
    if len(set(v)) <= 2:
        raise ValueError("密码字符过于单一")
    classes = sum([
        any(c.islower() for c in v),
        any(c.isupper() for c in v),
        any(c.isdigit() for c in v),
        any(not c.isalnum() for c in v),
    ])
    if classes < 2:
        raise ValueError("密码需至少包含两类字符（大小写/数字/符号）")
    return v


class PasswordChange(BaseModel):
    old_password: str
    new_password: str = Field(min_length=8, max_length=50)

    @field_validator("new_password")
    @classmethod
    def _strong(cls, v: str) -> str:
        return _check_password_strength(v)


class UserOut(BaseModel):
    id: int
    username: str
    name: str
    role: str
    role_name: str | None = None  # R15：角色显示名（自定义角色时不再是固定四选一）
    can_lead: bool = False  # R16：该账号是否具备「带团队」权限（可作为分管主管）
    is_active: bool
    manager_id: int | None = None  # R13 分管主管
    created_at: LocalDateTime

    model_config = {"from_attributes": True}


class UserCreate(BaseModel):
    # 黑盒线上问题：曾以纯空格用户名建号导致无法登录——限字母开头+字母/数字/下划线
    username: str = Field(min_length=2, max_length=50, pattern=r"^[a-zA-Z][a-zA-Z0-9_]{1,49}$")
    password: str = Field(min_length=8, max_length=50)  # 安全审计：提升最低长度

    @field_validator("username")
    @classmethod
    def _strip_username(cls, v: str) -> str:
        return v.strip()

    @field_validator("password")
    @classmethod
    def _strong(cls, v: str) -> str:
        return _check_password_strength(v)
    name: str = Field(min_length=1, max_length=50)
    # R15：角色改为角色库编码，合法性由接口层查库校验（不再限定四个内置值）
    role: str | None = Field(default=None, min_length=1, max_length=30)
    manager_id: int | None = None  # R13 分管主管


class UserUpdate(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=50)
    role: str | None = Field(default=None, min_length=1, max_length=30)
    is_active: bool | None = None
    password: str | None = Field(default=None, min_length=8, max_length=50)
    manager_id: int | None = None  # R13 分管主管

    @field_validator("password")
    @classmethod
    def _strong(cls, v: str | None) -> str | None:
        return _check_password_strength(v) if v is not None else None
