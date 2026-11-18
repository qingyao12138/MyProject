-- ============================================================
-- V4：用户长期记忆
-- 与 chat_history（短期多轮）互补：
--   chat_history 记「这次对话说了什么」，按 sessionId 取最近 N 轮；
--   user_memory  记「这个人是谁、关心什么」，跨会话长期生效。
-- 幂等脚本，可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS user_memory (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT       NOT NULL,
    -- profile：身份（学院/年级/专业）；preference：偏好；goal：目标；fact：其他事实
    kind            VARCHAR(24)  NOT NULL DEFAULT 'fact',
    content         VARCHAR(500) NOT NULL,
    -- 记下这句记忆是从哪个问题里抽出来的，便于回溯与人工纠错
    source_question VARCHAR(500),
    -- 被注入 prompt 的次数，用于「常用记忆优先」
    hit_count       INTEGER      NOT NULL DEFAULT 0,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_memory_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 同一用户下内容不重复（按 md5 建表达式唯一索引，避开长文本索引限制）
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_memory_content
    ON user_memory (user_id, md5(content));

CREATE INDEX IF NOT EXISTS idx_user_memory_user
    ON user_memory (user_id, update_time DESC);

COMMENT ON TABLE  user_memory                 IS '用户长期记忆，跨会话生效';
COMMENT ON COLUMN user_memory.kind            IS 'profile/preference/goal/fact';
COMMENT ON COLUMN user_memory.hit_count       IS '注入 prompt 的次数';
COMMENT ON COLUMN user_memory.source_question IS '产生该记忆的原始问题';
