-- ============================================================
-- V2 增量脚本：为多轮会话增加 session_id
-- 适用于已经初始化过的库；新库直接执行 init.sql 即可
-- 执行：docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v2-session.sql
-- ============================================================

ALTER TABLE chat_history ADD COLUMN IF NOT EXISTS session_id VARCHAR(64);

-- 历史数据按「一条问答一个会话」回填，保证旧记录仍可点击打开
UPDATE chat_history
SET session_id = 'legacy-' || id
WHERE session_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_chat_history_session
    ON chat_history(user_id, session_id, create_time);

COMMENT ON COLUMN chat_history.session_id IS '会话标识，多轮问答共用一个值';
