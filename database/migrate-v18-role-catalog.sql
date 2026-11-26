-- =============================================================
-- v18：角色可维护（2026-11-26）
--
-- 背景：角色原来是 6 个写死的名字，只能改「角色有哪些权限」，
-- 不能新增角色、不能改中文名。这一版把角色变成数据：
--   label    中文名（页面展示，可改）
--   builtin  内置标记（内置角色不可删除、不可改名；「恢复默认」只对它们有效）
--
-- 幂等：ADD COLUMN IF NOT EXISTS / ON CONFLICT DO NOTHING。
-- 执行：docker exec -i rag-postgres psql -U postgres -d student_rag < database/migrate-v18-role-catalog.sql
-- =============================================================

ALTER TABLE roles ADD COLUMN IF NOT EXISTS label VARCHAR(30);
ALTER TABLE roles ADD COLUMN IF NOT EXISTS builtin INTEGER NOT NULL DEFAULT 0;
ALTER TABLE roles ADD COLUMN IF NOT EXISTS description VARCHAR(200);
ALTER TABLE roles ADD COLUMN IF NOT EXISTS create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP;

-- 内置角色的中文名与标记（只补空的，不覆盖管理员后来改的名字）
UPDATE roles SET label = '学生'       WHERE name = 'STUDENT'    AND (label IS NULL OR label = '');
UPDATE roles SET label = '教师'       WHERE name = 'TEACHER'    AND (label IS NULL OR label = '');
UPDATE roles SET label = '超级管理员' WHERE name = 'ADMIN'      AND (label IS NULL OR label = '');
UPDATE roles SET label = '部门管理员' WHERE name = 'DEPT_ADMIN' AND (label IS NULL OR label = '');
UPDATE roles SET label = '审核员'     WHERE name = 'REVIEWER'   AND (label IS NULL OR label = '');
UPDATE roles SET label = '观察员'     WHERE name = 'AUDITOR'    AND (label IS NULL OR label = '');

UPDATE roles SET builtin = 1
WHERE name IN ('STUDENT', 'TEACHER', 'ADMIN', 'DEPT_ADMIN', 'REVIEWER', 'AUDITOR');

-- 角色名不能重复（原来没有这个约束，靠代码判重）
CREATE UNIQUE INDEX IF NOT EXISTS uk_roles_name ON roles (name);

-- 校验：6 个内置角色都有中文名
DO $$
DECLARE missing INT;
BEGIN
    SELECT count(*) INTO missing FROM roles WHERE builtin = 1 AND (label IS NULL OR label = '');
    IF missing > 0 THEN
        RAISE EXCEPTION 'v18 失败：有 % 个内置角色缺中文名', missing;
    END IF;
END $$;

-- 内置角色的说明（角色管理页展示用；只补空的）
UPDATE roles SET description = '注册即得：问答、历史、办事导航、记忆、反馈'
WHERE name = 'STUDENT' AND (description IS NULL OR description = '');
UPDATE roles SET description = '学生能力 + 上传教学资料（需审核）'
WHERE name = 'TEACHER' AND (description IS NULL OR description = '');
UPDATE roles SET description = '知识库审核、发布与下架'
WHERE name = 'REVIEWER' AND (description IS NULL OR description = '');
UPDATE roles SET description = '本部门文档上传与待解答问题'
WHERE name = 'DEPT_ADMIN' AND (description IS NULL OR description = '');
UPDATE roles SET description = '只读：统计、评价看板、审计日志、系统状态'
WHERE name = 'AUDITOR' AND (description IS NULL OR description = '');
UPDATE roles SET description = '全部权限，不可编辑、不可删除'
WHERE name = 'ADMIN' AND (description IS NULL OR description = '');
