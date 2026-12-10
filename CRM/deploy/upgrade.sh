#!/usr/bin/env bash
# crm-geo 升级脚本（R14 起）
#
# 背景：tar 覆盖解压只会更新同名文件，**不会删除**新版里已经去掉的旧文件。
# 旧文件若还引用已被删除的类型/常量（例如旧页面的 Workbench.tsx 引用 DashboardToday、
# TOUCH_METHOD），`tsc -b` 会把它一起编译并报 TS2305，导致 web 镜像构建失败。
#
# 本脚本先清理 backend/ frontend/ 再解压发布包，确保源码与发布包完全一致。
# 数据不受影响：MySQL 在 mysql_data 卷里，上传文件在 uploads_data 卷里。
#
# 用法（在服务器项目根目录的任意位置执行均可）：
#   bash deploy/upgrade.sh /path/to/crm-r15-release-20261020.tar.gz
# 包放在项目根目录、或 归档-*/发布包/ 里时，可省略参数自动取最新的 crm-r*-release-*.tar.gz：
#   bash deploy/upgrade.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

PKG="${1:-}"
if [ -z "$PKG" ]; then
  PKG="$(ls -1t "$ROOT"/crm-r*-release-*.tar.gz 2>/dev/null | head -1 || true)"
fi
if [ -z "$PKG" ]; then
  # 2026-12-10：根目录只留运行必需的，发布包收进了归档目录，这里补一条兜底路径
  PKG="$(ls -1t "$ROOT"/归档-*/发布包/crm-r*-release-*.tar.gz 2>/dev/null | head -1 || true)"
fi
if [ -z "$PKG" ] || [ ! -f "$PKG" ]; then
  echo "未找到发布包。用法：bash deploy/upgrade.sh /path/to/crm-r15-release-YYYYMMDD.tar.gz" >&2
  exit 1
fi

PORT="$(grep -E '^WEB_PORT=' deploy/.env 2>/dev/null | cut -d= -f2 | tr -d '[:space:]')"
PORT="${PORT:-18080}"
STAMP="$(date +%Y%m%d%H%M%S)"

echo "==> 项目目录：$ROOT"
echo "==> 发布包　：$PKG"

if [ -f deploy/.env ]; then
  cp deploy/.env "deploy/.env.bak.$STAMP"
  echo "==> 已备份 .env → deploy/.env.bak.$STAMP"
fi

echo "==> 备份旧源码 → deploy/src-backup-$STAMP.tar.gz"
tar czf "deploy/src-backup-$STAMP.tar.gz" \
  --exclude='node_modules' --exclude='dist' --exclude='.venv' \
  --exclude='__pycache__' --exclude='*.pyc' \
  backend frontend 2>/dev/null || true

echo "==> 清理旧源码（避免已废弃文件残留）"
rm -rf backend frontend

echo "==> 解压新源码"
tar xzf "$PKG" -C "$ROOT" backend frontend

echo "==> 重建镜像并启动（首次或依赖变化会久一些）"
cd deploy
docker compose build api web
if [ "${SKIP_UP:-0}" = "1" ]; then
  echo "==> SKIP_UP=1，仅构建不启动（自检用）"
  exit 0
fi
docker compose up -d

echo "==> 等待服务就绪"
for i in $(seq 1 20); do
  if curl -fsS "http://127.0.0.1:$PORT/healthz" >/dev/null 2>&1; then
    echo "==> 健康检查通过：http://127.0.0.1:$PORT/healthz"
    break
  fi
  sleep 3
  [ "$i" = "20" ] && echo "!! 健康检查未通过，请执行：docker logs crm-api --tail 50" >&2
done

docker compose ps
echo "==> 完成。前端有改动时浏览器请 Ctrl+F5 强刷。"
