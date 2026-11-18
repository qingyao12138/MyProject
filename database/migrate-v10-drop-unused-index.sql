-- v10: 删除无用的 pg_trgm 索引
--
-- 背景：idx_document_chunks_content_trgm 是早期为 content LIKE '%词%' 建的。
-- 中文分词结果绝大多数是两个字，两字词没有完整三元组，索引会退化成全表扫描，
-- 于是关键词通道改成了 content_tsv 倒排 + position() 兜底。
-- 之后全项目再无针对 content 的 LIKE/ILIKE 查询（唯一一处 LIKE '【%' 是前缀匹配，
-- trgm 索引也用不上）。10 万分块上，这个索引只剩写放大和磁盘占用。
--
-- 执行：
--   docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v10-drop-unused-index.sql

DROP INDEX IF EXISTS idx_document_chunks_content_trgm;

-- 保留 pg_trgm 扩展本身：DROP EXTENSION 会级联删除依赖它的对象，
-- 留着它没有运行时代价，也避免影响后续可能的数据治理脚本。
