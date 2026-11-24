-- =============================================================
-- v17：认证生命周期与上传完整性（对应测评报告 P0/P1）
--
-- 1) users.token_version
--    JWT 无状态，禁用/改密/降级后旧令牌在有效期内仍可用。加入版本号后：
--    令牌携带 ver，过滤器每次请求比对 users.token_version，不一致即 401。
--    改密、重置密码、启用/禁用、主动登出都会 +1。
--
-- 2) documents.content_hash
--    上传按 SHA-256 去重，避免同名/同内容重复入库（测评 SEC-09）。
--
-- 3) 历史数据修复
--    已发布（status=1）但一个分块都没有的文档，实际永远检索不到，
--    却会让"已发布文档数 / 覆盖率"虚高。统一改为下架（status=2），
--    由管理员在知识库页看到后重新上传或删除。
-- =============================================================

ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version INT NOT NULL DEFAULT 0;

ALTER TABLE documents ADD COLUMN IF NOT EXISTS content_hash VARCHAR(64);
CREATE INDEX IF NOT EXISTS idx_documents_content_hash
    ON documents(content_hash) WHERE deleted = 0;

UPDATE documents d
SET status = 2,
    update_time = now()
WHERE d.status = 1
  AND d.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM document_chunks c WHERE c.document_id = d.id);
