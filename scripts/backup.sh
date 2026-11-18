#!/usr/bin/env bash
#
# 一键备份：数据库 + 语料源文件 + 部署配置
#
# 用法：
#   ./scripts/backup.sh                 # 数据库 + 配置（默认）
#   WITH_DATA=1 ./scripts/backup.sh     # 额外打包 campus_data 源语料（7.5 万文件，很慢）
#   BACKUP_DIR=/data/bak ./scripts/backup.sh
#   KEEP=20 ./scripts/backup.sh         # 保留最近 20 份（默认 5）
#
# 为什么数据库用 pg_dump -Fc 而不是直接拷数据目录：
#   自定义格式自带压缩、支持 pg_restore 选择性恢复单表，
#   而且能在数据库运行中做一致性快照（直接拷文件会拿到不一致的页）。
#
# 为什么 campus_data 默认不打包：
#   它现在有 7.5 万个文件（含历史全量快照、附件），打包出来接近 1GB、要跑几分钟，
#   而其中真正不可再生的只有「源语料」本身——历史快照、体检报告都可以重跑。
#   需要完整归档时显式加 WITH_DATA=1。
set -euo pipefail

# Git Bash 会把参数里的 /tmp/... 当成 Windows 路径自动转换，
# 传给 docker exec 就变成「容器里不存在的 C:/Users/...」。
# 关掉这个转换；在 Linux/macOS 上这两个变量无副作用。
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

CONTAINER=${PG_CONTAINER:-rag-postgres}
DB=${PG_DB:-student_rag}
DB_USER=${PG_USER:-postgres}
BACKUP_DIR=${BACKUP_DIR:-./backups}
KEEP=${KEEP:-5}
WITH_DATA=${WITH_DATA:-0}

STAMP=$(date +%Y%m%d-%H%M%S)
DB_FILE="$BACKUP_DIR/student_rag-$STAMP.dump"
ASSET_FILE="$BACKUP_DIR/assets-$STAMP.tar.gz"

cd "$(dirname "$0")/.."

# ---------- 前置检查 ----------
if ! command -v docker >/dev/null 2>&1; then
  echo "[FAIL] 找不到 docker 命令" >&2
  exit 1
fi

if ! docker ps --format '{{.Names}}' | grep -qx "$CONTAINER"; then
  echo "[FAIL] 容器 $CONTAINER 未运行，先 docker compose up -d" >&2
  exit 1
fi

mkdir -p "$BACKUP_DIR"

# ---------- 1. 数据库 ----------
echo "[1/3] 导出数据库 $DB ..."
docker exec "$CONTAINER" pg_dump -U "$DB_USER" -d "$DB" -Fc -f /tmp/rag-backup.dump
docker cp "$CONTAINER:/tmp/rag-backup.dump" "$DB_FILE" >/dev/null
docker exec "$CONTAINER" rm -f /tmp/rag-backup.dump

# 校验：pg_dump 自定义格式的文件头必须是 PGDMP。
# 不校验的话，磁盘满/权限错时可能留下一个 0 字节文件，等到恢复那天才发现。
if [ ! -s "$DB_FILE" ]; then
  echo "[FAIL] 备份文件为空：$DB_FILE" >&2
  exit 1
fi
if [ "$(head -c 5 "$DB_FILE")" != "PGDMP" ]; then
  echo "[FAIL] 备份文件头不是 PGDMP，可能已损坏：$DB_FILE" >&2
  exit 1
fi

DB_SIZE=$(du -h "$DB_FILE" | cut -f1)
echo "      数据库备份完成：$DB_FILE ($DB_SIZE)"

# ---------- 2. 语料与配置 ----------
echo "[2/3] 打包配置 ..."
ASSET_LIST=()
[ -f .env ] && ASSET_LIST+=(".env")
[ -f docker-compose.yml ] && ASSET_LIST+=("docker-compose.yml")
[ -d database ] && ASSET_LIST+=("database")
[ -f 系统技术手册.md ] && ASSET_LIST+=("系统技术手册.md")
if [ "$WITH_DATA" = "1" ] && [ -d campus_data ]; then
  echo "      WITH_DATA=1：包含 campus_data（文件数多，请耐心等待）"
  ASSET_LIST+=("campus_data")
fi

if [ ${#ASSET_LIST[@]} -gt 0 ]; then
  tar -czf "$ASSET_FILE" "${ASSET_LIST[@]}" 2>/dev/null
  ASSET_SIZE=$(du -h "$ASSET_FILE" | cut -f1)
  echo "      配置打包完成：$ASSET_FILE ($ASSET_SIZE)"
else
  echo "      [WARN] 没有找到可打包的配置文件，跳过"
fi

# ---------- 3. 保留策略 ----------
# 按份数而不是按天数：答辩前可能一天备份十几次，按天数会把同一天的挤在一起，
# 按份数能保证「总有最近 N 次可回退」。
echo "[3/3] 清理旧备份（保留最近 $KEEP 份）..."
for pattern in 'student_rag-*.dump' 'assets-*.tar.gz'; do
  COUNT=$(find "$BACKUP_DIR" -maxdepth 1 -name "$pattern" -type f | wc -l)
  if [ "$COUNT" -gt "$KEEP" ]; then
    find "$BACKUP_DIR" -maxdepth 1 -name "$pattern" -type f -printf '%T@ %p\n' \
      | sort -n | head -n $((COUNT - KEEP)) | cut -d' ' -f2- \
      | while read -r old; do
          rm -f "$old"
          echo "      已删除旧备份：$old"
        done
  fi
done

echo
echo "备份完成。"
echo "  数据库：$DB_FILE"
[ -f "$ASSET_FILE" ] && echo "  语料配置：$ASSET_FILE"
echo "  恢复命令：./scripts/restore.sh $DB_FILE"
