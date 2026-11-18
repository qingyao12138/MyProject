#!/usr/bin/env bash
#
# 从 pg_dump 自定义格式备份恢复数据库
#
# 用法：
#   ./scripts/restore.sh backups/student_rag-20261118-220000.dump
#   FORCE=1 ./scripts/restore.sh <file>     # 跳过交互确认（仅供自动化）
#   KEEP_BACKEND=1 ./scripts/restore.sh <file>  # 不停止后端（不推荐）
#
# 恢复会先 DROP 现有对象再重建（pg_restore --clean）。
# 脚本会在动手前自动做一次「恢复前快照」，恢复错了还能退回来。
set -euo pipefail

# 同 backup.sh：阻止 Git Bash 把容器内 /tmp 路径转成 Windows 路径
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

CONTAINER=${PG_CONTAINER:-rag-postgres}
DB=${PG_DB:-student_rag}
DB_USER=${PG_USER:-postgres}
KEEP_BACKEND=${KEEP_BACKEND:-0}

cd "$(dirname "$0")/.."

FILE=${1:-}
if [ -z "$FILE" ]; then
  echo "用法：$0 <备份文件.dump>" >&2
  echo "可用备份：" >&2
  ls -1t backups/*.dump 2>/dev/null | head -10 >&2 || echo "  （backups/ 下没有 .dump 文件）" >&2
  exit 1
fi
if [ ! -f "$FILE" ]; then
  echo "[FAIL] 文件不存在：$FILE" >&2
  exit 1
fi
if [ "$(head -c 5 "$FILE")" != "PGDMP" ]; then
  echo "[FAIL] 不是 pg_dump 自定义格式：$FILE" >&2
  exit 1
fi

echo "即将用以下备份覆盖数据库："
echo "  备份文件：$FILE"
echo "  目标容器：$CONTAINER / 数据库：$DB"
echo "  这会删除当前库里的所有表和数据，然后用备份重建。"
echo

if [ "${FORCE:-0}" != "1" ]; then
  read -r -p "确认继续？输入 yes 继续，其他任意输入取消：" answer
  if [ "$answer" != "yes" ]; then
    echo "已取消。"
    exit 0
  fi
fi

# ---------- 恢复前快照 ----------
SAFETY="./backups/before-restore-$(date +%Y%m%d-%H%M%S).dump"
mkdir -p ./backups
echo "[1/4] 恢复前快照：$SAFETY"
docker exec "$CONTAINER" pg_dump -U "$DB_USER" -d "$DB" -Fc -f /tmp/rag-safety.dump
docker cp "$CONTAINER:/tmp/rag-safety.dump" "$SAFETY" >/dev/null
docker exec "$CONTAINER" rm -f /tmp/rag-safety.dump

# ---------- 停后端 ----------
if [ "$KEEP_BACKEND" != "1" ]; then
  echo "[2/4] 停止后端（避免恢复期间它继续写库）..."
  docker compose stop backend >/dev/null 2>&1 || true
else
  echo "[2/4] 按要求保留后端运行（恢复期间写入可能失败）"
fi

# ---------- 恢复 ----------
echo "[3/4] 恢复中 ..."
docker cp "$FILE" "$CONTAINER:/tmp/rag-restore.dump" >/dev/null
# --clean --if-exists：先删旧对象；--no-owner：避免备份里的角色名在当前库不存在
docker exec "$CONTAINER" pg_restore -U "$DB_USER" -d "$DB" \
  --clean --if-exists --no-owner --verbose /tmp/rag-restore.dump 2>&1 \
  | grep -E "ERROR|FATAL" | head -20 || true
docker exec "$CONTAINER" rm -f /tmp/rag-restore.dump

# ---------- 起后端 ----------
if [ "$KEEP_BACKEND" != "1" ]; then
  echo "[4/4] 启动后端 ..."
  docker compose start backend >/dev/null 2>&1 || true
  echo -n "      等待健康检查 "
  for _ in $(seq 1 40); do
    if curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/health 2>/dev/null | grep -q "200"; then
      echo "OK"
      break
    fi
    echo -n "."
    sleep 3
  done
  echo
else
  echo "[4/4] 跳过启动后端"
fi

echo
echo "恢复完成。"
echo "  恢复前快照：$SAFETY（若数据不对，可用它再恢复一次）"
echo "  建议核对：docker exec $CONTAINER psql -U $DB_USER -d $DB -c 'SELECT COUNT(*) FROM documents;'"
