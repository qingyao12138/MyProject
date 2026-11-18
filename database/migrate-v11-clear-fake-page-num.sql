-- v11: 清掉写死的假页码
--
-- 历史原因：入库时对每个分块执行 setPageNum(1)，解析器并未产出真实页码。
-- 结果前端每条引用都显示「第 1 页」，评委一眼看出是假的。
-- 现在入库不再写页码，这里把历史数据里那些假的 1 清成 NULL，
-- 前端遇到 NULL 就不显示位置，比显示错误页码诚实。
--
-- 执行：
--   docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v11-clear-fake-page-num.sql

UPDATE document_chunks SET page_num = NULL WHERE page_num = 1;

-- 更新后统计一下剩余分布，确认没有漏网
-- SELECT page_num, count(*) FROM document_chunks GROUP BY page_num;
