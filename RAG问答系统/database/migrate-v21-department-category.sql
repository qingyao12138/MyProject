-- =============================================================
-- v21：部门增加「机构分类」
--
-- 背景：部门下拉是平铺的 49 条，学生找一个学院要滚很久；
-- 官网「机构设置」本身是按 党群 / 行政 / 教学 / 教辅 / 附属 / 校办企业
-- 六个栏目组织的，下拉照这个分组才符合师生的查找习惯。
--
-- 取值（与官网栏目名一一对应）：
--   PARTY       党群机构
--   ADMIN       行政机构
--   TEACHING    教学机构（各学院、书院、培训/继续教育）
--   SUPPORT     教辅机构（图书馆、档案馆、实验室管理处）
--   AFFILIATED  附属机构（附属中小学、基础教育集团）
--   ENTERPRISE  校办企业（官网该栏目为空，暂未使用）
--
-- 分类依据：https://www.xync.edu.cn/jgsz/ 下 dqjg / xzjg / jxjg / jfjg / fsjg 五个页面
-- 抓取于 2026-11-13 的语料。官网把若干单位写成「A（B、C）」的形式（如
-- 「图书馆(档案馆)」「附属中学（附属小学）」），本系统按单位拆开建记录，
-- 拆分后的每个部门沿用原栏目的分类。
--
-- 幂等：ADD COLUMN IF NOT EXISTS + 按 name 回填，重复执行安全。
-- =============================================================

ALTER TABLE departments ADD COLUMN IF NOT EXISTS category VARCHAR(20);

COMMENT ON COLUMN departments.category IS
    '机构分类：PARTY 党群 / ADMIN 行政 / TEACHING 教学 / SUPPORT 教辅 / AFFILIATED 附属 / ENTERPRISE 校办企业';

-- 教学机构：18 个二级学院 + 秦都书院 + 培训学院 + 继续教育学院
UPDATE departments SET category = 'TEACHING'
WHERE name IN (
    '文学与传播学院', '数学与统计学院', '物理与电子工程学院', '化学与化工学院',
    '历史文化学院', '地理与环境学院', '外国语学院', '马克思主义学院',
    '计算机学院', '体育学院', '美术学院', '于右任书法学院', '音乐学院',
    '教育科学学院', '经济与管理学院', '设计学院', '秦都书院',
    '培训学院', '继续教育学院'
);

-- 党群机构
UPDATE departments SET category = 'PARTY'
WHERE name IN (
    '党政办公室', '党委组织部', '党委宣传部', '党委统战部',
    '学生工作处', '工会委员会', '团委', '纪委办公室'
);

-- 行政机构
UPDATE departments SET category = 'ADMIN'
WHERE name IN (
    '教务处', '人事处', '科学研究处', '发展规划与社会合作处',
    '学科建设办公室', '财务与资产管理处', '审计处', '基建处',
    '后勤保障与安全保卫处', '国际交流处', '离退休工作处',
    '信息化建设办公室', '招生就业处', '就业指导中心',
    '教学质量评估中心', '国有资产管理处', '学报编辑部'
);

-- 教辅机构
UPDATE departments SET category = 'SUPPORT'
WHERE name IN ('图书馆', '档案馆', '实验室管理处');

-- 附属机构
UPDATE departments SET category = 'AFFILIATED'
WHERE name IN ('附属中学', '附属小学', '基础教育集团');

CREATE INDEX IF NOT EXISTS idx_departments_category ON departments (category);

-- 自检：先把未匹配到名单的部门名称打出来，再兜底归到行政机构。
-- 不直接 RAISE EXCEPTION：以后手工新增的部门不应该因为跑一次迁移就失败，
-- 但必须留痕——名字打出来，才知道是名单该补还是确实属于行政。
DO $$
DECLARE
    missing text;
BEGIN
    SELECT string_agg(name, '、') INTO missing
    FROM departments WHERE category IS NULL;
    IF missing IS NOT NULL THEN
        RAISE NOTICE '以下部门不在官网分类名单中，已兜底归为行政机构，请确认：%', missing;
    END IF;
END $$;

UPDATE departments SET category = 'ADMIN' WHERE category IS NULL;
