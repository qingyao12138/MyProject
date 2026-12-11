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

-- 关键：授权的不是 document_tables 本身，而是只含「已审核文档」的视图。
-- 表级授权的问题是：上传时表格就写进库（status=0 待审核），驳回的文档表格也留着——
-- 直接授表等于任何学生都能通过提示注入读到还没审核、甚至被驳回的全部结构化数据。
-- 视图把「审批后才能被看到」的产品语义在 SQL 路径上同样执行。
-- （PG 视图默认以 owner 权限执行，rag_reader 不需要底层表权限。）
CREATE OR REPLACE VIEW document_tables_public AS
SELECT t.id, t.document_id, t.sheet_name, t.columns, t.rows, t.row_count
FROM document_tables t
JOIN documents d ON d.id = t.document_id AND d.status = 1 AND d.deleted = 0;

COMMENT ON VIEW document_tables_public IS '视图：只暴露已发布未删除文档的结构化表格，供只读账号查询';

GRANT SELECT ON document_tables_public TO rag_reader;

-- 保险：即使有人误执行了全库授权，这里也会撤销
REVOKE ALL ON document_tables FROM rag_reader;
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
echo "完成。rag_reader 只能 SELECT document_tables_public（仅已审核文档）；"
echo "其他表一律拒绝（permission denied），待审核/已驳回文档的表格也读不到。"
