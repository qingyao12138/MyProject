#!/bin/sh
# 把 .env 里的 ADMIN_PASSWORD 强制写回数据库（让 .env 成为唯一权威）。
#
# 为什么要这个脚本：种子只在 admin **不存在**时才建号设密码，
# 之后改 .env 的 ADMIN_PASSWORD 不会同步到库里，表现就是「密码明明改对了却 401」。
#
# 用法（在 deploy 目录）：sh reset-admin-password.sh
set -e
cd "$(dirname "$0")"

if [ ! -f .env ]; then
  echo "找不到 .env，先 cp .env.example .env 并填好 SECRET_KEY / ADMIN_PASSWORD" >&2
  exit 1
fi

get() { grep -E "^$1=" .env | head -1 | cut -d= -f2- | tr -d '\r'; }

USER_NAME=$(get ADMIN_USERNAME)
PASS=$(get ADMIN_PASSWORD)
ROOT_PW=$(get MYSQL_ROOT_PASSWORD)

[ -n "$USER_NAME" ] || USER_NAME=admin
if [ -z "$PASS" ]; then
  echo ".env 里 ADMIN_PASSWORD 为空，先填一个（至少 8 位）" >&2
  exit 1
fi

# 用 api 容器里的依赖算 bcrypt 哈希，省得宿主机装包；密码走环境变量，不进命令行历史
HASH=$(docker exec -e PW="$PASS" crm-api python -c \
  "import os; from app.core.security import hash_password; print(hash_password(os.environ['PW']))")

if [ -z "$HASH" ]; then
  echo "生成哈希失败，确认 crm-api 容器在运行（docker compose ps）" >&2
  exit 1
fi

printf "update sys_users set password_hash='%s' where username='%s';\n" "$HASH" "$USER_NAME" \
  | docker exec -i crm-mysql mysql --default-character-set=utf8mb4 -uroot -p"$ROOT_PW" crm_geo 2>/dev/null

echo "已重置：$USER_NAME 的密码 = .env 里的 ADMIN_PASSWORD"
echo "现在去 http://localhost:${WEB_PORT:-18080} 用这组账号登录"
