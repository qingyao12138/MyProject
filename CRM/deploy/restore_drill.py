"""备份恢复演练（P5 验收 1 后半）：备份 → 清库 → 还原 → 行数精确核对。

默认在独立演练库 crm_drill 上跑，不动生产数据。
用法：python restore_drill.py [db_name]
"""

import gzip
import subprocess
import sys
import time

CONTAINER = "crm-mysql"
DB = sys.argv[1] if len(sys.argv) > 1 else "crm_drill"


def mysql(sql: str, database: str | None = DB) -> str:
    cmd = ["docker", "exec", "-i", CONTAINER,
           "sh", "-c",
           f'mysql -N -uroot -p"$MYSQL_ROOT_PASSWORD" {database or ""}']
    p = subprocess.run(cmd, input=sql.encode(), capture_output=True)
    if p.returncode != 0:
        raise RuntimeError(p.stderr.decode()[:300])
    return p.stdout.decode()


def counts() -> dict[str, int]:
    out = mysql(
        "SELECT table_name FROM information_schema.tables "
        f"WHERE table_schema='{DB}' AND table_name LIKE 'crm_%' "
        "ORDER BY table_name;"
    )
    tables = [t.strip() for t in out.strip().splitlines() if t.strip()]
    result = {}
    for t in tables:
        n = mysql(f"SELECT COUNT(*) FROM `{t}`;").strip()
        result[t] = int(n)
    return result


print(f"== drill on database: {DB} ==")
before = counts()
print("before:", before)
assert before and sum(before.values()) > 0, "no data to drill"

print("== 1. backup ==")
p = subprocess.run(
    ["docker", "exec", CONTAINER, "sh", "-c",
     'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction ' + DB],
    capture_output=True,
)
assert p.returncode == 0, p.stderr.decode()[:200]
dump = p.stdout
print(f"dump size: {len(dump)} bytes")

print("== 2. destroy (truncate) ==")
for t in before:
    mysql(f"SET FOREIGN_KEY_CHECKS=0; TRUNCATE TABLE `{t}`; SET FOREIGN_KEY_CHECKS=1;")
after_destroy = counts()
assert sum(after_destroy.values()) == 0, f"truncate failed: {after_destroy}"
print("all tables empty")

print("== 3. restore ==")
restore = subprocess.run(
    ["docker", "exec", "-i", CONTAINER, "sh", "-c",
     f'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" {DB}'],
    input=dump, capture_output=True,
)
assert restore.returncode == 0, restore.stderr.decode()[:300]

print("== 4. verify counts ==")
after = counts()
print("after:", after)
assert after == before, f"MISMATCH before={before} after={after}"
print("RESTORE DRILL OK — exact row counts match")
