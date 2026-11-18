#!/usr/bin/env bash
#
# 创建 / 更新 NL2SQL 专用只读账号 rag_reader
#
# 为什么需要它：
#   TableQueryService 会执行「模型生成的 SQL」。应用层校验再严也只是字符串检查，
#   真正兜底的是数据库权限——只授 document_tables 的 SELECT，
#   即使模型被提示注入写成 `select ... from users`，执行时也会被数据库拒绝。
#
# 用法：
#   ./scripts/setup-reader.sh
#
# 密码从 .env 的 RAG_READER_PASSWORD 读取。脚本可重复执行（已存在则改密码）。
set -euo pipefail

export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

cd "$(dirname "$0")/.."

CONTAINER=${PG_CONTAINER:-rag-postgres}
DB=${PG_DB:-student_rag}
DB_USER=${PG_USER:-postgres}

if [ ! -f .env ]; then
  echo "[FAIL] 找不到 .env" >&2
  exit 1
fi

# shellcheck disable=SC1091
set -a
. ./.env
set +a

READER_PWD=${RAG_READER_PASSWORD:-}
if [ -z "$READER_PWD" ]; then
  echo "[FAIL] .env 里没有 RAG_READER_PASSWORD" >&2
  exit 1
fi

if ! docker ps --format '{{.Names}}' | grep -qx "$CONTAINER"; then
  echo "[FAIL] 容器 $CONTAINER 未运行" >&2
  exit 1
fi

echo "[1/2] 创建或更新账号 rag_reader ..."
# 密码只含字母数字下划线（openssl rand -hex 生成），无引号注入风险
docker exec -i "$CONTAINER" psql -U "$DB_USER" -d "$DB" -v ON_ERROR_STOP=1 <<SQL
DO \$\$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'rag_reader') THEN
        CREATE ROLE rag_reader LOGIN PASSWORD '${READER_PWD}';
    ELSE
        ALTER ROLE rag_reader LOGIN PASSWORD '${READER_PWD}';
    END IF;
END
\$\$;

-- 只给 USAGE，不给 CREATE
REVOKE ALL ON SCHEMA public FROM rag_reader;
GRANT USAGE ON SCHEMA public TO rag_reader;

-- 唯一被授权的表。users / chat_history / documents / document_chunks 一律不授
GRANT SELECT ON document_tables TO rag_reader;

-- 保险：即使有人误执行了全库授权，这里也会撤销
REVOKE ALL ON users FROM rag_reader;
REVOKE ALL ON chat_history FROM rag_reader;
REVOKE ALL ON documents FROM rag_reader;
REVOKE ALL ON document_chunks FROM rag_reader;
SQL

echo "[2/2] 验证权限边界 ..."
docker exec "$CONTAINER" psql -U "$DB_USER" -d "$DB" -tAc \
  "SELECT grantee || ' -> ' || table_name || ':' || string_agg(privilege_type, ',')
   FROM information_schema.role_table_grants
   WHERE grantee = 'rag_reader'
   GROUP BY grantee, table_name;"

echo
echo "完成。rag_reader 只能 SELECT document_tables；其他表一律拒绝（permission denied）。"
