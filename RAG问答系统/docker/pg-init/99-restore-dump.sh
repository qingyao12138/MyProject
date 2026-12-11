#!/bin/bash
# 数据库首次初始化：有备份就恢复备份，没有就只跑 init.sql 建空表。
#
# 只在 postgres 数据卷为空时执行一次（官方镜像的 entrypoint 机制）。
# 执行顺序由文件名前缀决定：00-init.sql 先建表建索引，99-restore-dump.sh 后跑；
# 脚本会先把 public schema 整个删掉再恢复，所以 init.sql 那一步相当于白跑——
# 但保留它，是为了「没带 dump 也能起来看看界面」这个降级场景。
#
# 注意：镜像的 entrypoint 在文件没有执行位时会用 `source` 方式加载，
# 所以这里不能用 exit，否则会把整个入口脚本一起结束掉。
set -e

DUMP_DIR=/dump
DUMP_FILE="$DUMP_DIR/student_rag.dump"

echo "=========================================================="
if [ ! -f "$DUMP_FILE" ]; then
    echo "[初始化] 未发现 $DUMP_FILE"
    echo "[初始化] 仅执行 init.sql，得到的是空表结构。"
    echo "[初始化] 关键词检索依赖的 content_tsv 需要重新入库才会回填。"
    echo "[初始化] 要带数据，把备份放到 Demo/migrate_out/student_rag.dump 后执行："
    echo "[初始化]   docker compose down -v && docker compose up -d"
    echo "=========================================================="
else
    echo "[初始化] 发现数据库备份：$(du -h "$DUMP_FILE" | cut -f1)"
    echo "[初始化] 清空 public schema（init.sql 建的空表一并丢弃）"
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
DROP SCHEMA IF EXISTS public CASCADE;
CREATE SCHEMA public;
GRANT ALL ON SCHEMA public TO CURRENT_USER;
SQL

    echo "[初始化] 开始恢复，分块表有近 10 万行向量数据，约需 3~6 分钟..."
    # --no-owner / --no-acl：备份里若有别的角色名，换机器后不会因为角色不存在而报错
    # 不加 ON_ERROR_STOP：pg_restore 碰到「已存在」这类无害错误会继续，最后统一看统计
    pg_restore \
        --username "$POSTGRES_USER" \
        --dbname "$POSTGRES_DB" \
        --no-owner \
        --no-acl \
        --jobs 4 \
        "$DUMP_FILE" 2>&1 | tail -20 || true

    echo "[初始化] dump 之后重放迁移："
    echo "[初始化]   上面的 DROP SCHEMA 把 entrypoint 先跑过的 01~12 迁移一并抹掉了，"
    echo "[初始化]   而 dump 可能早于最新迁移（如 10-28 的旧 dump 缺 v5/v8/v9/v11 的表和列）——"
    echo "[初始化]   不重放的话，恢复出来的库跑不动当前后端（五轮审计 4.2）"
    for f in /docker-entrypoint-initdb.d/0[1-9]-*.sql /docker-entrypoint-initdb.d/1[0-2]-*.sql; do
        [ -f "$f" ] || continue
        echo "[初始化]   重放 $(basename "$f")"
        # 迁移全部幂等（IF NOT EXISTS / IF EXISTS），重放安全；单条失败继续，
        # 由下方关键列断言兜底判定成败
        psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -f "$f" >/dev/null || \
            echo "[初始化]   [WARN] $(basename "$f") 有报错，看断言结果"
    done

    echo "[初始化] 断言关键列（缺列 = 后端对应接口 500）："
    psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -Atc "
SELECT CASE WHEN count(*) = 6
            THEN '  [OK] 登录安全(v8)/文档日期(v11)/审计(v9)/表格(v1) 关键列齐全'
            ELSE '  [FAIL] 缺 ' || (6 - count(*)) || ' 个关键列，请核对上方重放日志' END
FROM information_schema.columns
WHERE table_schema = 'public'
  AND ((table_name = 'users'            AND column_name = 'failed_attempts')
    OR (table_name = 'users'            AND column_name = 'locked_until')
    OR (table_name = 'documents'        AND column_name = 'published_at')
    OR (table_name = 'documents'        AND column_name = 'expires_at')
    OR (table_name = 'operation_log'    AND column_name = 'module')
    OR (table_name = 'document_tables'  AND column_name = 'rows'));
" || true

    echo "[初始化] 刷新统计信息（不做这一步首次查询会走顺序扫，慢到 10 秒）"
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
        -c "ANALYZE;" >/dev/null

    echo "[初始化] 校验结果："
    psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -At -F '  ' -c "
SELECT '  文档数（未删除）   ' || count(*) FROM documents WHERE deleted = 0
UNION ALL SELECT '  分块数             ' || count(*) FROM document_chunks
UNION ALL SELECT '  content_tsv 已回填 ' || count(*) FROM document_chunks WHERE content_tsv IS NOT NULL
UNION ALL SELECT '  pgvector 扩展      ' || CASE WHEN count(*)>0 THEN '已安装' ELSE '缺失' END
       FROM pg_extension WHERE extname = 'vector'
UNION ALL SELECT '  库大小             ' || pg_size_pretty(pg_database_size(current_database()));
" || true
    echo "=========================================================="
fi
