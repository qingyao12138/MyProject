-- v11: 补 documents 的发布时间与失效时间
--
-- 这两列在 Java 实体（Document.publishedAt / expiresAt）和 5 处检索 SQL
-- （ChunkSearchMapper 的年份过滤）里都在用，但**整个仓库的 .sql 里都没有创建过它们**——
-- 只存在于作者本机，靠 tools/backfill_doc_dates.py 事后回填。
-- 后果：空库初始化后，文档列表 SELECT 直接报 column doesn't exist，
-- 年份过滤的检索也会 500。这是"仓库重建不出可用数据库"的核心缺口之一。
--
-- 执行：
--   docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v11-document-dates.sql

ALTER TABLE documents ADD COLUMN IF NOT EXISTS published_at DATE;
ALTER TABLE documents ADD COLUMN IF NOT EXISTS expires_at   DATE;

COMMENT ON COLUMN documents.published_at IS '发布日期（正文/文件名解析或人工回填），年份过滤与时效收敛的依据';
COMMENT ON COLUMN documents.expires_at   IS '失效日期。为空表示长期有效；预留字段，检索侧尚未强制过滤';

-- 年份过滤与后续"过期不下发"的检索条件都会用到
CREATE INDEX IF NOT EXISTS idx_documents_published_at ON documents(published_at);
CREATE INDEX IF NOT EXISTS idx_documents_expires_at   ON documents(expires_at);
