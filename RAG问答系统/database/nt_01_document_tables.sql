-- ============================================================
-- 表格 NL2SQL：结构化表格存储
-- Excel(POI) / PDF(tabula) 解析时把行列数据完整存进来，
-- 聚合类问题（多少/统计/平均）走 SQL 精确计算，不靠模型点数。
--
-- 设计取舍：
--   * 一行一个 sheet/表格区，rows 用 jsonb 存二维数组，不拆列建字段——
--     语料里的表异构性太强（补考安排、微专业课程、考点分配……），
--     为每张表手工建模不可维护，通用 schema + LLM 生成 SQL 才扩展得动。
--   * 只读链路：查询侧永远 SELECT 这一张表，不碰业务表。
-- ============================================================

CREATE TABLE IF NOT EXISTS document_tables (
    id          BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL,
    sheet_name  TEXT   NOT NULL,               -- Excel 的 sheet 名 / PDF 表格区标题
    columns     JSONB  NOT NULL,               -- ["列1","列2",...] 表头
    rows        JSONB  NOT NULL,               -- [["a","b",...],...] 全部数据行
    row_count   INT    NOT NULL DEFAULT 0,
    created_at  TIMESTAMP DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_document_tables_doc ON document_tables(document_id);

COMMENT ON TABLE document_tables IS '结构化表格存储：解析时从 Excel/PDF 抽出的行列数据，NL2SQL 数据源';
