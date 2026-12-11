-- v9: 操作审计日志
--
-- 原表只有 user_id / operation / create_time，回答不了审计最关心的四个问题：
-- 谁、从哪个 IP、做了什么、成功没有。补齐这些要素。
-- username 冗余存储：用户被删除后仍能从日志还原操作人，否则只剩一个悬空外键。
--
-- 执行：
--   docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v9-operation-log.sql

ALTER TABLE operation_log
    ADD COLUMN IF NOT EXISTS username  VARCHAR(64),
    ADD COLUMN IF NOT EXISTS module    VARCHAR(32),
    ADD COLUMN IF NOT EXISTS detail    TEXT,
    ADD COLUMN IF NOT EXISTS ip        VARCHAR(64),
    ADD COLUMN IF NOT EXISTS result    SMALLINT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS error_msg VARCHAR(500),
    ADD COLUMN IF NOT EXISTS cost_ms   INT;

COMMENT ON COLUMN operation_log.module    IS '模块：AUTH / KNOWLEDGE / CHAT / USER';
COMMENT ON COLUMN operation_log.operation IS '动作，如：登录、上传文档、审核发布';
COMMENT ON COLUMN operation_log.detail    IS '操作对象摘要（参数 JSON，密码已脱敏）';
COMMENT ON COLUMN operation_log.result    IS '1 成功，0 失败';
COMMENT ON COLUMN operation_log.cost_ms   IS '接口耗时（毫秒）';
COMMENT ON COLUMN operation_log.username  IS '操作人用户名（冗余，用户删除后仍可追溯）';
COMMENT ON COLUMN operation_log.ip        IS '来源 IP（优先取 X-Forwarded-For 第一段）';

-- 看板默认按时间倒序翻页，这条索引决定翻页成本
CREATE INDEX IF NOT EXISTS idx_operation_log_create_time ON operation_log (create_time DESC);
CREATE INDEX IF NOT EXISTS idx_operation_log_user_id     ON operation_log (user_id);
CREATE INDEX IF NOT EXISTS idx_operation_log_module      ON operation_log (module);
