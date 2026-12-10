"""API 公共依赖：当前用户解析（每次请求实时校验，03 §1）。"""

from fastapi import Depends, UploadFile
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session

from app.core.errors import ForbiddenError, UnauthorizedError
from app.core.security import decode_token
from app.db.session import get_db
from app.models.sys import SysUser

bearer_scheme = HTTPBearer(auto_error=False)


def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
    db: Session = Depends(get_db),
) -> SysUser:
    if credentials is None:
        raise UnauthorizedError("未登录")
    payload = decode_token(credentials.credentials, expected_type="access")
    user = db.query(SysUser).filter(SysUser.id == int(payload["sub"])).first()
    if not user or not user.is_active:
        raise UnauthorizedError("账号不存在或已停用")
    return user


def require_admin(user: SysUser = Depends(get_current_user)) -> SysUser:
    if user.role != "admin":
        raise ForbiddenError("需要管理员权限")
    return user


def require_permission(key: str, action: str = "执行该操作"):
    """按权限点鉴权依赖（R15：角色模板可自定义后，管理入口不再按角色字符串判断）。

    以 Depends 挂在端点：先鉴权、后校验请求体，无权时返回 403 而非 422。
    """

    def _checker(user: SysUser = Depends(get_current_user), db: Session = Depends(get_db)) -> SysUser:
        from app.services.perms import can, load_user_perms

        if not can(load_user_perms(db, user), key):
            raise ForbiddenError(f"当前账号无权{action}（{key} 已关闭）")
        return user

    return _checker


def require_roles(*roles: str, action: str = "执行该操作"):
    """按角色鉴权依赖（黑盒 SEC-01/SEC-03）。

    必须以 Depends 挂在端点上：FastAPI 先解析依赖、后校验请求体，
    保证无权角色在参数不全时也先收到 403 而不是 422（先鉴权、后参数校验）。
    """

    def _checker(user: SysUser = Depends(get_current_user)) -> SysUser:
        if user.role not in roles:
            raise ForbiddenError(f"当前角色无权{action}")
        return user

    return _checker


async def read_upload(file: "UploadFile") -> bytes:
    """读上传文件并限制大小（P5 安全审计：防超大文件耗尽内存）。"""
    from app.core.config import get_settings
    from app.core.errors import BadRequestError

    max_bytes = get_settings().MAX_UPLOAD_MB * 1024 * 1024
    content = await file.read(max_bytes + 1)
    if len(content) > max_bytes:
        raise BadRequestError(f"文件超过 {get_settings().MAX_UPLOAD_MB}MB 限制")
    return content
