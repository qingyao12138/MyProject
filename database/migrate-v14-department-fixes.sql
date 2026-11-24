-- =============================================================
-- v14：部门种子修正（2026-11-24，官网核实后）
--
-- 核实来源：咸阳师范学院官网 2026 年数据（学生资助中心 2026-2027 学年国家助学金
-- 名额分配通知按 17 个二级学院划分、2026 级新生群公告、招生简章）
-- + 2022 年度部门决算（党群 10 / 行政 21 / 教学 17 / 教辅 3 / 附属 2）
-- + 语料子站标题（反映 2023-2026 的机构合并情况）。
--
-- v13 预置了 38 个，本脚本修正为：
--   1) 补漏 12 个：3 个教学学院 + 8 个行政/教辅 + 附属小学
--   2) 改正 2 个名称：招生办公室→招生就业处、培训教育学院→培训学院
--   3) 合并 1 个：就业指导中心并入招生就业处（软删）
-- 幂等：重复执行无副作用。
-- =============================================================

-- 1. 补漏
INSERT INTO departments (name, contact) VALUES
    ('外国语学院', NULL),
    ('历史文化学院', NULL),
    ('经济与管理学院', NULL),
    ('纪委办公室', NULL),
    ('学科建设办公室', NULL),
    ('信息化建设办公室', NULL),
    ('实验室管理处', NULL),
    ('国有资产管理处', NULL),
    ('继续教育学院', NULL),
    ('档案馆', NULL),
    ('学报编辑部', NULL),
    ('附属小学', NULL)
ON CONFLICT (name) WHERE deleted = 0 DO NOTHING;

-- 2. 改名（目标名不存在时才改，避免唯一索引冲突）
UPDATE departments SET name = '招生就业处', update_time = now()
WHERE name = '招生办公室' AND deleted = 0
  AND NOT EXISTS (SELECT 1 FROM departments WHERE name = '招生就业处' AND deleted = 0);

UPDATE departments SET name = '培训学院', update_time = now()
WHERE name = '培训教育学院' AND deleted = 0
  AND NOT EXISTS (SELECT 1 FROM departments WHERE name = '培训学院' AND deleted = 0);

-- 3. 合并：就业指导中心与招生办公室是同一机构（招生就业处），软删前者
--    （其历史文档/待解答问题保留原 department_id 指向——软删部门名仍可 JOIN 展示）
UPDATE departments SET deleted = 1, update_time = now()
WHERE name = '就业指导中心' AND deleted = 0;
