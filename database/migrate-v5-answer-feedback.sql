-- ============================================================
-- V5：答案级评价（好评 / 差评）
--
-- 与已有的 feedback 表是两回事：
--   feedback        用户主动提意见（"这个问题答错了"），是工单；
--   answer_feedback 每条 AI 回答下的一个赞/踩，是结构化指标，用来算满意度、
--                   找知识库缺口。
-- 两者不能合并：一个是低频人工输入，一个是每条回答都可能产生的埋点。
-- 幂等脚本，可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS answer_feedback (
    id           BIGSERIAL PRIMARY KEY,
    -- 指向 chat_history 里的那一条回答。回答被删则评价一起删，不留孤儿数据
    history_id   BIGINT      NOT NULL,
    user_id      BIGINT      NOT NULL,
    -- 1 = 好评，-1 = 差评。不用 0，避免"没评价"和"中性"混淆
    rating       SMALLINT    NOT NULL,
    -- 差评原因：答非所问 / 资料缺失 / 内容有误 / 引用不准 / 太慢 / 其他
    -- 好评时为 NULL
    reason       VARCHAR(30),
    -- 用户补充说明（可空，限 500 字，Controller 侧截断）
    comment      VARCHAR(500),
    -- 问题快照：缺口清单直接 group by 这一列，不必回表 join 大文本
    question     VARCHAR(500),
    -- 提交时的思考档位：用来回答"开思考到底有没有让用户更满意"这个答辩必问的问题
    think_level  VARCHAR(16),
    -- 该回答是否来自缓存命中：缓存答案不重新生成，可能信息已旧，值得单独看
    cached       BOOLEAN     NOT NULL DEFAULT FALSE,
    create_time  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_answer_feedback_history FOREIGN KEY (history_id)
        REFERENCES chat_history (id) ON DELETE CASCADE,
    CONSTRAINT fk_answer_feedback_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_answer_feedback_rating CHECK (rating IN (1, -1))
);

-- 同一个人对同一条回答只保留一个评价：改主意就覆盖，不堆重复记录。
-- 有了这个约束，"好评改差评"就是一次 upsert，统计里不会重复计数
CREATE UNIQUE INDEX IF NOT EXISTS uk_answer_feedback_once
    ON answer_feedback (history_id, user_id);

-- 看板主要按时间倒序拉最近差评
CREATE INDEX IF NOT EXISTS idx_answer_feedback_rating_time
    ON answer_feedback (rating, create_time DESC);

-- 缺口清单按问题聚合
CREATE INDEX IF NOT EXISTS idx_answer_feedback_question
    ON answer_feedback (question);
