#!/usr/bin/env sh
# 每日 mysqldump 备份，保留 14 份（06 §6）。cron: 30 2 * * * /path/to/backup.sh
set -eu

BACKUP_DIR="${BACKUP_DIR:-/var/backups/crm-geo}"
CONTAINER="crm-mysql"
DB="crm_geo"
KEEP=14

mkdir -p "$BACKUP_DIR"
STAMP=$(date +%Y%m%d-%H%M%S)
FILE="$BACKUP_DIR/crm_geo-$STAMP.sql.gz"

docker exec "$CONTAINER" sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines '"$DB" \
  | gzip > "$FILE"

# 保留最近 KEEP 份
ls -1t "$BACKUP_DIR"/crm_geo-*.sql.gz 2>/dev/null | tail -n +$((KEEP + 1)) | xargs -r rm -f

echo "backup done: $FILE"
