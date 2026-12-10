"""应用配置：全部来自环境变量（.env），不含任何 geo 环境变量。"""

from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    # 数据库
    DATABASE_URL: str = "sqlite:///./crm_geo.db"

    # JWT
    SECRET_KEY: str = "change-me-in-production"
    JWT_ALGORITHM: str = "HS256"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 30
    REFRESH_TOKEN_EXPIRE_DAYS: int = 7

    # 初始管理员（seeds 幂等注入）
    ADMIN_USERNAME: str = "admin"
    ADMIN_PASSWORD: str = "admin123"
    ADMIN_NAME: str = "管理员"

    # 黑盒 R5 缺陷O：线上默认只建 admin；需要演示/多角色账号时置 true（密码统一 Demo!2026）
    DEMO_ACCOUNTS: bool = False

    # 安全加固（P5 安全审计）
    ALLOWED_ORIGINS: str = "http://localhost:5173,http://localhost:8080"  # 逗号分隔；同源部署可为空
    MAX_UPLOAD_MB: int = 10
    UPLOAD_DIR: str = "./uploads"  # R13 合同附件存储目录（docker 部署挂卷持久化）
    LOGIN_RATE_LIMIT: int = 5           # 同一用户名窗口内失败次数上限（黑盒 BUG-13 收紧）
    LOGIN_RATE_WINDOW_SECONDS: int = 300

    # 时区固定 Asia/Shanghai，应用层统一 naive 本地时间
    TIMEZONE: str = "Asia/Shanghai"

    # 应用
    APP_TITLE: str = "crm-geo API"
    API_PREFIX: str = "/api/v1"


@lru_cache
def get_settings() -> Settings:
    return Settings()
