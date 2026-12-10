# crm-geo 后端镜像
FROM python:3.12-slim

WORKDIR /srv/app

ENV PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1

COPY pyproject.toml ./
COPY alembic.ini ./
COPY alembic ./alembic
COPY app ./app

RUN pip install --no-cache-dir .

EXPOSE 8000

# 启动：建表+种子（幂等）→ 起服务（06 §6：单 worker 跑 APScheduler 的约定，P3 起）
CMD ["sh", "-c", "uvicorn app.main:app --host 0.0.0.0 --port 8000"]
