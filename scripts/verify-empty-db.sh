#!/usr/bin/env bash
#
# 空库验证：用一个全新的、独立的容器从 docker-entrypoint-initdb.d 建库，
# 检查 schema 是否完整。不碰现有 rag-postgres，也不需要单独的数据卷。
#
# 为什么必须做：三轮审查指出 init.sql 停在 v1，光看文件列表判断不了"到底还缺什么"。
# 只有真正跑一遍空库初始化，才能证明换台机器部署能起来。
#
# 用法：./scripts/verify-empty-db.sh
set -uo pipefail

export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

cd "$(dirname "$0")/.."

NAME=rag-verify-pg
PORT=15432
FAIL=0

cleanup() {
  docker rm -f "$NAME" >/dev/null 2>&1 || true
}
trap cleanup EXIT
cleanup

echo "[1/4] 启动临时空库容器（监听 127.0.0.1:${PORT}）"
docker run -d --name "$NAME" \
  -e POSTGRES_PASSWORD=verify-only \
  -e POSTGRES_DB=student_rag \
  -p "127.0.0.1:${PORT}:5432" \
  -v "$PWD/database/init.sql:/docker-entrypoint-initdb.d/00-init.sql:ro" \
  -v "$PWD/database/migrate-v2-session.sql:/docker-entrypoint-initdb.d/01-session.sql:ro" \
  -v "$PWD/database/migrate-v3-hybrid.sql:/docker-entrypoint-initdb.d/02-hybrid.sql:ro" \
  -v "$PWD/database/migrate-v4-memory.sql:/docker-entrypoint-initdb.d/03-memory.sql:ro" \
  -v "$PWD/database/migrate-v5-answer-feedback.sql:/docker-entrypoint-initdb.d/04-answer-feedback.sql:ro" \
  -v "$PWD/database/migrate-v6-source-url.sql:/docker-entrypoint-initdb.d/05-source-url.sql:ro" \
  -v "$PWD/database/migrate-v7-session-title.sql:/docker-entrypoint-initdb.d/06-session-title.sql:ro" \
  -v "$PWD/database/migrate-v8-login-security.sql:/docker-entrypoint-initdb.d/07-login-security.sql:ro" \
  -v "$PWD/database/migrate-v9-operation-log.sql:/docker-entrypoint-initdb.d/08-operation-log.sql:ro" \
  -v "$PWD/database/migrate-v10-drop-unused-index.sql:/docker-entrypoint-initdb.d/09-drop-unused-index.sql:ro" \
  -v "$PWD/database/migrate-v11-document-dates.sql:/docker-entrypoint-initdb.d/10-document-dates.sql:ro" \
  -v "$PWD/database/nt_01_document_tables.sql:/docker-entrypoint-initdb.d/11-document-tables.sql:ro" \
  -v "$PWD/database/nt_02_document_summaries.sql:/docker-entrypoint-initdb.d/12-document-summaries.sql:ro" \
  -v "$PWD/database/migrate-v12-departments.sql:/docker-entrypoint-initdb.d/13-departments.sql:ro" \
  -v "$PWD/database/99z-comments.sql:/docker-entrypoint-initdb.d/99z-comments.sql:ro" \
  pgvector/pgvector:pg16 >/dev/null || { echo "[FAIL] 容器启动失败"; exit 1; }

echo "[2/4] 等待初始化脚本执行完成"
READY=0
for _ in $(seq 1 60); do
  sleep 2
  if docker exec "$NAME" psql -U postgres -d student_rag -tAc \
      "SELECT to_regclass('public.documents') IS NOT NULL;" 2>/dev/null | grep -q t; then
    READY=1
    break
  fi
done
if [ "$READY" != "1" ]; then
  echo "[FAIL] 60 秒内未建出 documents 表，初始化脚本可能报错了："
  docker logs "$NAME" 2>&1 | tail -30
  exit 1
fi

# 初始化脚本是逐个文件执行的，表建出来不代表后面的迁移都跑完，再给几秒
sleep 6
echo "  初始化完成"

q() { docker exec "$NAME" psql -U postgres -d student_rag -tAc "$1" 2>/dev/null | tr -d '[:space:]'; }

echo "[3/4] 检查表"
for t in users chat_history operation_log documents document_chunks document_parents \
         user_memory answer_feedback document_tables document_summaries roles user_roles \
         navigation feedback departments pending_questions \
         permissions role_permissions user_permissions; do
  v=$(q "SELECT to_regclass('public.$t') IS NOT NULL;")
  if [ "$v" = "t" ]; then printf '  [OK]   %s\n' "$t"
  else printf '  [FAIL] %s 不存在\n' "$t"; FAIL=$((FAIL+1)); fi
done

# 表注释由 99z-comments.sql 在所有建表脚本之后执行。
# 之前把 COMMENT 放在 init.sql 末尾，document_summaries 还没建出来就报错，
# 所以这里专门盯一下「注释是否真的写上了」，而不是只看表在不在。
for t in users document_summaries document_tables; do
  v=$(q "SELECT obj_description('public.$t'::regclass) IS NOT NULL;")
  if [ "$v" = "t" ]; then printf '  [OK]   %s 有注释\n' "$t"
  else printf '  [FAIL] %s 缺注释（99z-comments.sql 未执行）\n' "$t"; FAIL=$((FAIL+1)); fi
done

echo "[4/4] 检查关键列（每一条都对应一个曾经 500 的接口）"
check_col() { # $1=表 $2=列 $3=说明
  v=$(q "SELECT count(*) FROM information_schema.columns WHERE table_name='$1' AND column_name='$2';")
  if [ "$v" = "1" ]; then printf '  [OK]   %s.%s  %s\n' "$1" "$2" "$3"
  else printf '  [FAIL] %s.%s 缺失  %s\n' "$1" "$2" "$3"; FAIL=$((FAIL+1)); fi
}
check_col users          failed_attempts  "登录失败计数"
check_col users          locked_until     "账号锁定"
check_col chat_history   session_title    "会话列表"
check_col documents      published_at     "文档列表 / 年份过滤"
check_col documents      expires_at       "时效字段"
check_col documents      source_url       "原文链接"
check_col operation_log  module           "审计写入"
check_col operation_log  ip               "审计写入"
check_col document_chunks parent_id      "父块窗口"
check_col document_tables rows           "NL2SQL"
check_col users           department_id  "部门管理员归属"
check_col documents       department_id  "文档部门标记"
check_col pending_questions question     "待解答问题"
check_col pending_questions status       "待解答流转"
check_col users           token_version  "令牌失效"
check_col documents       content_hash   "上传去重"

echo
echo "============================================"
if [ "$FAIL" -eq 0 ]; then
  echo " 空库 schema 完整：可以从仓库重建出可用的数据库"
else
  echo " 有 $FAIL 项缺失，空库部署仍会 500"
fi
echo "============================================"
[ "$FAIL" -eq 0 ] || exit 1
