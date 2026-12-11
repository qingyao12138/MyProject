-- =============================================================
-- v23：高频问答沉淀为办事导航卡片
--
-- 学生在问答里反复问的同一件事（及其相似问法），按会话数达到阈值后，
-- 由系统聚合成一张「导航卡片」候选，交给管理员审核；通过后写入 navigation 上架。
--
-- 与 init.sql 同步。可重复执行。
-- =============================================================

CREATE TABLE IF NOT EXISTS nav_candidate (
    id BIGSERIAL PRIMARY KEY,
    -- 簇标识：代表问题的归一化 hash，用于防重复生成
    cluster_key VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    steps TEXT,
    materials TEXT,
    department VARCHAR(100),
    contact VARCHAR(100),
    -- 簇内原始问题，换行分隔（给审核人看“学生到底怎么问的”）
    sample_questions TEXT,
    -- 簇内问答总次数 / 涉及的会话数（去重）
    ask_count INT NOT NULL DEFAULT 0,
    session_count INT NOT NULL DEFAULT 0,
    -- 0 待审核 / 1 已通过（已上架） / 2 已驳回
    status INT NOT NULL DEFAULT 0,
    -- 通过后生成的 navigation.id
    nav_id BIGINT,
    reviewer_id BIGINT,
    review_time TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_nav_candidate_cluster UNIQUE (cluster_key)
);

CREATE INDEX IF NOT EXISTS idx_nav_candidate_status ON nav_candidate (status);

COMMENT ON TABLE nav_candidate IS '高频问答聚合出的办事导航卡片候选（待管理员审核）';
COMMENT ON COLUMN nav_candidate.cluster_key IS '问题簇标识（归一化问题的 MD5），唯一，防重复生成';
COMMENT ON COLUMN nav_candidate.status IS '0 待审核 / 1 已通过已上架 / 2 已驳回';
