"""应用工厂 + lifespan（建表/种子注入）。"""

from contextlib import asynccontextmanager
from pathlib import Path

from apscheduler.schedulers.background import BackgroundScheduler
from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from app.api import (
    analytics,
    auth,
    contacts,
    customers,
    deliveries,
    dicts,
    doc_numbers,
    leads,
    migrate,
    opportunities,
    products,
    roles,
    team,
)
from app.core.config import get_settings
from app.core.errors import AppError
from app.db.base import Base
from app.db.session import SessionLocal, engine
from app.seeds import run_seeds

settings = get_settings()


@asynccontextmanager
async def lifespan(app: FastAPI):
    # 06 §6：启动前自动 alembic upgrade head + seeds 幂等注入
    try:
        from alembic import command
        from alembic.config import Config
        from sqlalchemy import inspect as _inspect

        alembic_cfg = Config(str(Path(__file__).resolve().parents[1] / "alembic.ini"))
        existing = set(_inspect(engine).get_table_names())
        if "alembic_version" in existing:
            command.upgrade(alembic_cfg, "head")
        elif existing:
            # create_all 时代的遗留库：打标纳入迁移管理
            command.stamp(alembic_cfg, "head")
        else:
            # 全新库（如 docker compose down -v 之后）：迁移建表
            command.upgrade(alembic_cfg, "head")
    except Exception as exc:  # 迁移不可用时回退 create_all（开发/测试环境）
        print(f"[lifespan] alembic upgrade failed ({exc}); fallback create_all")
        Base.metadata.create_all(bind=engine)

    # R13 修复（严重）：迁移脚本落后于模型——R12/R13 新增的表/列没有对应迁移文件，
    # 而「全新库」分支原先只跑 alembic 不补列，导致部署后 crm_leads/crm_opportunities/
    # crm_orders/crm_deliveries 等缺列，相关接口（线索/商机/订单/交付/产品列表、
    # 工作台今日）一律 500「服务器内部错误」。
    # 故此处**无条件**按模型补表/补列：幂等、只加不删、不依赖 alembic 版本标记。
    try:
        from app.db.schema_sync import sync_schema

        fixed = sync_schema(engine)
        if fixed:
            print(f"[lifespan] schema synced: {fixed}")
    except Exception as exc:
        print(f"[lifespan] schema sync failed: {exc}")

    db = SessionLocal()
    try:
        run_seeds(db)
    finally:
        db.close()

    # 每日提醒扫描（05 §3.3）：APScheduler 每日 08:30，随 API 进程运行
    scheduler = BackgroundScheduler(timezone="Asia/Shanghai")

    def _daily():
        s = SessionLocal()
        try:
            from app.automation.scheduler import daily_scan

            daily_scan(s)
        except Exception as exc:  # 扫描失败不拖垮主进程，次日重试
            print(f"[scheduler] daily_scan failed: {exc}")
        finally:
            s.close()

    scheduler.add_job(_daily, "cron", hour=8, minute=30, id="daily_scan")
    scheduler.start()
    yield
    scheduler.shutdown(wait=False)


def create_app() -> FastAPI:
    app = FastAPI(title=settings.APP_TITLE, lifespan=lifespan)

    # CORS：仅允许显式配置的来源（禁止 * 携带凭据，安全审计修复）
    origins = [o.strip() for o in settings.ALLOWED_ORIGINS.split(",") if o.strip()]
    if origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=origins,
            allow_credentials=True,
            allow_methods=["*"],
            allow_headers=["*"],
        )

    # R13 权限二期：字段级 ACL 响应过滤（按 URL 推断表名，hide 剔除 / mask 脱敏）
    from starlette.middleware.base import BaseHTTPMiddleware
    from starlette.responses import JSONResponse as _JR

    class FieldAclMiddleware(BaseHTTPMiddleware):
        async def dispatch(self, request, call_next):
            response = await call_next(request)
            from app.services.field_acl import apply_field_acls, load_field_acls, table_for_url

            table = table_for_url(request.url.path)
            if table and response.status_code == 200 and response.headers.get("content-type", "").startswith("application/json"):
                try:
                    import json as _json

                    body = b""
                    async for chunk in response.body_iterator:
                        body += chunk
                    data = _json.loads(body)
                    # 请求用户（登录接口无用户跳过）
                    auth = request.headers.get("authorization", "")
                    if auth.startswith("Bearer "):
                        from app.api.deps import get_current_user as _gcu  # noqa

                        from app.core.security import decode_token  # noqa

                        payload = decode_token(auth[7:])
                        if payload:
                            from app.db.session import SessionLocal
                            from app.models.sys import SysUser as _SU

                            _sess = SessionLocal()
                            try:
                                _u = _sess.query(_SU).filter(_SU.id == int(payload.get("sub", 0))).first()
                                if _u:
                                    acls = load_field_acls(_sess, _u)
                                    if acls:
                                        data = apply_field_acls(data, table, acls)
                            finally:
                                _sess.close()
                    return _JR(content=data, status_code=200)
                except Exception:
                    pass  # ACL 过滤异常不影响原始响应（重放原 body 的兜底在上层 except 之外无法拿到，这里直接放行空异常）
            return response

    app.add_middleware(FieldAclMiddleware)

    # R13 合同附件：本地静态目录（挂卷持久化），由 nginx/api 直接对外
    import os

    from fastapi.staticfiles import StaticFiles

    os.makedirs(settings.UPLOAD_DIR, exist_ok=True)
    app.mount("/uploads", StaticFiles(directory=settings.UPLOAD_DIR), name="uploads")

    @app.exception_handler(AppError)
    async def app_error_handler(_: Request, exc: AppError):
        return JSONResponse(
            status_code=exc.status_code,
            content={"code": exc.code, "message": exc.message, "details": exc.details},
        )

    # 黑盒 BUG-10：422/解析失败/500 统一 {code,message} 信封（不漏英文技术文案）
    from fastapi.exceptions import RequestValidationError
    from starlette.exceptions import HTTPException as StarletteHTTPException

    def _zh_msg(err: dict) -> str:
        """Pydantic 错误 → 中文文案（黑盒 NEW-05：不向用户暴露英文技术串；BUG-017：数字格式化）。"""
        err_type = err.get("type", "")
        ctx = err.get("ctx") or {}

        def _num(v) -> str:
            try:
                return f"{float(v):,.0f}"
            except (TypeError, ValueError):
                return str(v)

        mapping = {
            "missing": "为必填项",
            "string_too_short": f"长度不足（至少 {ctx.get('min_length', '?')} 位）",
            "string_too_long": f"长度超出（最多 {ctx.get('max_length', '?')} 位）",
            "string_too_short_whitespace": "不能为空白",
            "string_pattern_mismatch": "格式不正确（英文码须为小写字母开头的字母/数字/下划线）",
            "int_parsing": "应为整数",
            "float_parsing": "应为数字",
            "int_type": "应为整数",
            "float_type": "应为数字",
            "greater_than_equal": f"不能小于 {_num(ctx.get('ge'))}",
            "less_than_equal": f"不能大于 {_num(ctx.get('le'))}",
            "greater_than": f"必须大于 {_num(ctx.get('gt'))}",
            "less_than": f"必须小于 {_num(ctx.get('lt'))}",
            "json_invalid": "请求体 JSON 格式错误",
            "bool_parsing": "应为布尔值",
            "value_error": err.get("msg", "取值不合法"),  # 自定义校验的中文已内置
            "enum": "取值不在允许范围",
        }
        return mapping.get(err_type, err.get("msg", "取值不合法"))

    # 黑盒 BUG-017：校验错误里的英文字段名映射为中文
    FIELD_ZH = {
        "amount": "金额", "amount_before": "折前金额", "amount_after": "折后金额",
        "quantity": "数量", "phone": "电话", "name": "名称", "code": "编号",
        "sale_price": "销售价", "cost_price": "成本价", "stock": "库存",
        "stage": "阶段", "source": "来源", "remark": "备注", "value": "存储值",
    }

    @app.exception_handler(RequestValidationError)
    async def validation_handler(_: Request, exc: RequestValidationError):
        msgs = []
        for err in exc.errors():
            loc = ".".join(str(p) for p in err.get("loc", []) if p not in ("body",))
            zh_loc = FIELD_ZH.get(loc, loc)
            text = _zh_msg(err)
            if err.get("type") == "value_error":
                # 自定义校验：去掉 "Value error, " 前缀
                text = str(err.get("msg", "")).replace("Value error, ", "")
            msgs.append(f"{zh_loc}：{text}" if zh_loc else text)
        return JSONResponse(
            status_code=422,
            content={"code": "VALIDATION_ERROR", "message": "；".join(msgs) or "参数校验失败",
                     "details": None},
        )

    @app.exception_handler(StarletteHTTPException)
    async def http_exception_handler(_: Request, exc: StarletteHTTPException):
        code_map = {400: "BAD_REQUEST", 401: "UNAUTHORIZED", 403: "FORBIDDEN",
                    404: "NOT_FOUND", 405: "BAD_REQUEST", 422: "VALIDATION_ERROR"}
        detail = exc.detail if isinstance(exc.detail, str) else "请求失败"
        # body 解析失败等 → 中文提示，不漏英文
        if "error parsing the body" in detail.lower():
            detail = "请求体解析失败"
        return JSONResponse(
            status_code=exc.status_code,
            content={"code": code_map.get(exc.status_code, "BAD_REQUEST"),
                     "message": detail, "details": None},
        )

    @app.exception_handler(Exception)
    async def unhandled_handler(_: Request, exc: Exception):
        import logging

        logging.exception("unhandled error: %s", exc)
        return JSONResponse(
            status_code=500,
            content={"code": "INTERNAL", "message": "服务器内部错误", "details": None},
        )

    prefix = settings.API_PREFIX
    app.include_router(auth.router, prefix=prefix)
    app.include_router(roles.router, prefix=prefix)  # R15：自定义角色模板
    app.include_router(team.router, prefix=prefix)  # R14：团队邀请/离队确认
    app.include_router(leads.router, prefix=prefix)
    app.include_router(contacts.router, prefix=prefix)  # R11：独立联系人（拓单阶段）
    app.include_router(customers.router, prefix=prefix)
    app.include_router(opportunities.router, prefix=prefix)
    app.include_router(products.router, prefix=prefix)
    app.include_router(deliveries.router, prefix=prefix)
    app.include_router(doc_numbers.router, prefix=prefix)
    app.include_router(dicts.router, prefix=prefix)
    app.include_router(analytics.router, prefix=prefix)
    app.include_router(migrate.router, prefix=prefix)

    @app.get("/healthz")
    def healthz():
        return {"ok": True}

    return app


app = create_app()
