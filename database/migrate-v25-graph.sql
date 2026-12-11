-- ============================================================
-- V25：校园轻量知识图谱（GraphRAG 底座）
--
-- 目的：让系统能回答「多跳」问题，例如
--   「计算机学院负责哪些办事事项」——问句里只有部门，答案却在导航条目上；
--   「形势与政策在哪个教室上」——问句里只有课程，答案在教室上。
-- 纯向量检索对这类问题很吃亏：问句与答案分属两种实体，字面毫无重叠。
--
-- 设计取舍：
--   * 不做通用 NER/关系抽取。8GB 显存上让 9B 模型抽实体既慢又不稳，
--     数据源全是结构化的（部门表、导航表、文档归属、课表 CSV），直接映射成三元组。
--   * 两张表：实体 + 关系，均为幂等 DDL；重建时整表清空重灌，不增量追。
--   * 图谱只作检索的补充通道，查不到就返回空，绝不阻断主链路。
-- 幂等脚本，可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS graph_entity (
    id            BIGSERIAL PRIMARY KEY,
    -- 实体类型：DEPARTMENT / NAVIGATION / DOCUMENT / COURSE / TEACHER / ROOM
    type          VARCHAR(32)  NOT NULL,
    -- 展示名（原文）
    name          VARCHAR(255) NOT NULL,
    -- 归一化键：小写 + 去空白标点，用于问句子串匹配
    norm_key      VARCHAR(255) NOT NULL,
    -- 可选归属部门（实体本身属于某学院/处室时填）
    department_id BIGINT,
    -- 附加属性（JSON），如课程的上课周次、时间
    props         TEXT,
    create_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 同一类型下同名实体只保留一条，重建/重复导入不会堆重复节点
CREATE UNIQUE INDEX IF NOT EXISTS uk_graph_entity_type_name
    ON graph_entity (type, norm_key);

-- 问句匹配走 norm_key；匹配是逐行 substring，节点量在百级，无需额外索引也能接受，
-- 但保留一个便于将来量级上升
CREATE INDEX IF NOT EXISTS idx_graph_entity_norm ON graph_entity (norm_key);

CREATE TABLE IF NOT EXISTS graph_relation (
    id          BIGSERIAL PRIMARY KEY,
    source_id   BIGINT      NOT NULL REFERENCES graph_entity (id) ON DELETE CASCADE,
    target_id   BIGINT      NOT NULL REFERENCES graph_entity (id) ON DELETE CASCADE,
    -- 关系名：OFFERED_BY / TAUGHT_BY / HELD_IN / BELONGS_TO
    relation    VARCHAR(48) NOT NULL,
    -- 关系属性（JSON），如某门课的上课星期与节次
    props       TEXT,
    weight      DOUBLE PRECISION NOT NULL DEFAULT 1,
    create_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_graph_relation_self CHECK (source_id <> target_id)
);

-- 同一条三元组只保留一条
CREATE UNIQUE INDEX IF NOT EXISTS uk_graph_relation_triple
    ON graph_relation (source_id, target_id, relation);

-- 查询按两端找边，两个方向都要
CREATE INDEX IF NOT EXISTS idx_graph_relation_source ON graph_relation (source_id);
CREATE INDEX IF NOT EXISTS idx_graph_relation_target ON graph_relation (target_id);
