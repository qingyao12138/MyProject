#!/usr/bin/env sh
# 备份恢复演练（P5 验收 1 后半）：备份 → 清库 → 还原 → 行数核对。
# 用法：sh restore_drill.sh
#   DB=crm_drill（默认，安全）——在独立演练库上验证备份/恢复链路，不动生产数据；
#   DB=crm_geo BACKUP_DIR=... 显式指定才演练生产库（会清表，仅演练环境）。
set -eu

CONTAINER="crm-mysql"
DB="${DB:-crm_drill}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"

echo "== 1. 生成备份 =="
mkdir -p "$BACKUP_DIR"
STAMP=$(date +%Y%m%d-%H%M%S)
FILE="$BACKUP_DIR/drill-$STAMP.sql.gz"
docker exec "$CONTAINER" sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction '"$DB" | gzip > "$FILE"
echo "backup: $FILE ($(wc -c < "$FILE") bytes)"

echo "== 2. 记录当前行数 =="
BEFORE=$(docker exec "$CONTAINER" sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "
SELECT CONCAT(table_name, '=', table_rows) FROM information_schema.tables
WHERE table_schema='"$DB"' AND table_name LIKE 'crm_%' ORDER BY table_name;"' 2>/dev/null)
echo "$BEFORE"

echo "== 3. 清空业务表（演练破坏） =="
docker exec "$CONTAINER" sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "
SET FOREIGN_KEY_CHECKS=0;
$(echo "$BEFORE" | cut -d= -f1 | sed 's/^/TRUNCATE TABLE '"$DB"'.;/;s/$/;/')
SET FOREIGN_KEY_CHECKS=1;"' 2>/dev/null

echo "== 4. 还原 =="
gunzip < "$FILE" | docker exec -i "$CONTAINER" sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" '"$DB"'' 

echo "== 5. 核对行数 =="
AFTER=$(docker exec "$CONTAINER" sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "
SELECT CONCAT(table_name, '=', table_rows) FROM information_schema.tables
WHERE table_schema='"$DB"' AND table_name LIKE 'crm_%' ORDER BY table_name;"' 2>/dev/null)
echo "$AFTER"
if [ "$BEFORE" = "$AFTER" ]; then
  echo "RESTORE DRILL OK — rows match"
else
  echo "RESTORE DRILL MISMATCH — inspect manually (information_schema is approximate; use COUNT(*) for precision)"
fi
