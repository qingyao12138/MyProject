-- ============================================================
-- V3 增量脚本：混合检索（向量召回 + 关键词召回）
-- 适用于已经初始化过的库；新库直接执行 init.sql 即可
-- 执行：docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v3-hybrid.sql
-- ============================================================

-- 三元组相似度扩展，用于中文关键词召回（中文本没有空格，tsvector 无法直接分词）
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 关键词召回走 content 的 ILIKE 匹配，gin_trgm_ops 让 '%词%' 也能命中索引
CREATE INDEX IF NOT EXISTS idx_document_chunks_content_trgm
    ON document_chunks USING gin (content gin_trgm_ops);

-- 向量召回使用的 HNSW 索引（init.sql 中已建，这里兜底保证老库也有）
CREATE INDEX IF NOT EXISTS idx_document_chunks_embedding
    ON document_chunks USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 200);

COMMENT ON INDEX idx_document_chunks_content_trgm IS '混合检索关键词通道使用';
COMMENT ON COLUMN document_chunks.embedding IS '分块向量，由 bge-m3 生成，与 content 同表存储，向量与关键词两路召回共用';
