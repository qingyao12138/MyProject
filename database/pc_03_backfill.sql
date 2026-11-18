-- 第 3 步：回填子块 parent_id（分批提交，能看到进度，也不会长时间持锁）
-- 取「同一文档内第一个 first_chunk_id 不大于自己的父块」，走 (document_id, first_chunk_id) 复合索引。
\set ON_ERROR_STOP on

DO $$
DECLARE
    lo      bigint := 0;
    hi      bigint;
    maxid   bigint;
    batch   bigint := 20000;
    touched bigint;
BEGIN
    SELECT max(id) INTO maxid FROM document_chunks;
    WHILE lo <= maxid LOOP
        hi := lo + batch - 1;
        UPDATE document_chunks c
        SET parent_id = sub.pid
        FROM (
            SELECT c2.id AS cid,
                   (SELECT p.id
                    FROM document_parents p
                    WHERE p.document_id = c2.document_id
                      AND p.first_chunk_id <= c2.id
                    ORDER BY p.first_chunk_id DESC
                    LIMIT 1) AS pid
            FROM document_chunks c2
            WHERE c2.id BETWEEN lo AND hi
        ) sub
        WHERE c.id = sub.cid
          AND sub.pid IS NOT NULL;

        GET DIAGNOSTICS touched = ROW_COUNT;
        RAISE NOTICE 'batch % ~ % : % rows', lo, hi, touched;
        lo := hi + 1;
    END LOOP;
END $$;

SELECT 'chunks_with_parent' AS item, count(*)::text AS val FROM document_chunks WHERE parent_id IS NOT NULL
UNION ALL SELECT 'chunks_without_parent', count(*)::text FROM document_chunks WHERE parent_id IS NULL;
