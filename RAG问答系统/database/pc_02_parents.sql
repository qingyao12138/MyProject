-- 第 2 步：由现有子块生成父块
-- 归桶规则：有【文档·章节】前缀的按章节分（章节就是天然父块），
--          没有前缀的按累计约 1100 字分（短文档整篇即一块父块）。
TRUNCATE document_parents RESTART IDENTITY;

CREATE TEMP TABLE chunk_bucket AS
WITH base AS (
    SELECT id, document_id, content,
           CASE WHEN content LIKE '【%'
                THEN substring(content FROM '^【[^】]*】')
                ELSE '' END AS chapter
    FROM document_chunks
)
SELECT b.id AS chunk_id, b.document_id, b.chapter, b.content,
       COALESCE((b.cum - length(b.content)) / 1100, 0) AS bucket
FROM (
    SELECT id, document_id, content, chapter,
           sum(length(content)) OVER (PARTITION BY document_id, chapter ORDER BY id
               ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS cum
    FROM base
) b;

INSERT INTO document_parents (document_id, parent_index, content, chapter, first_chunk_id, chunk_count, char_count)
SELECT b.document_id,
       row_number() OVER (PARTITION BY b.document_id ORDER BY min(b.chunk_id)) - 1,
       CASE WHEN b.chapter = ''
            THEN string_agg(regexp_replace(b.content, '^【[^】]*】\s*\n?', ''), E'\n' ORDER BY b.chunk_id)
            ELSE b.chapter || E'\n' || string_agg(regexp_replace(b.content, '^【[^】]*】\s*\n?', ''), E'\n' ORDER BY b.chunk_id)
       END,
       NULLIF(b.chapter, ''),
       min(b.chunk_id),
       count(*),
       sum(length(b.content))
FROM chunk_bucket b
GROUP BY b.document_id, b.chapter, b.bucket;

DROP TABLE chunk_bucket;

SELECT count(*) AS parents_created FROM document_parents;
