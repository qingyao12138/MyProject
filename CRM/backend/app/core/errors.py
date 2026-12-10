"""异常体系：业务异常 → 统一错误响应 {code, message, details}（见 03 文档 §1/§2）。"""

from typing import Any


class AppError(Exception):
    """业务异常基类。api 层由全局 handler 转为 JSON 响应。"""

    status_code: int = 400
    code: str = "BAD_REQUEST"

    def __init__(self, message: str, details: Any = None):
        self.message = message
        self.details = details
        super().__init__(message)


class BadRequestError(AppError):
    status_code = 400
    code = "BAD_REQUEST"


class UnauthorizedError(AppError):
    status_code = 401
    code = "UNAUTHORIZED"


class ForbiddenError(AppError):
    status_code = 403
    code = "FORBIDDEN"


class NotFoundError(AppError):
    """资源不存在（含越权探测——不区分「不存在」与「无权看」，统一 404）。"""

    status_code = 404
    code = "NOT_FOUND"


class StateConflictError(AppError):
    """状态机非法流转（paid 回退、won 改 open 等）。"""

    status_code = 409
    code = "STATE_CONFLICT"


class DuplicateError(AppError):
    status_code = 409
    code = "DUPLICATE"


class RateLimitError(AppError):
    status_code = 429  # 黑盒 BUG-19：限速用标准 429
    code = "TOO_MANY_REQUESTS"
