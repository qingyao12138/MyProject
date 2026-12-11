-- =============================================================
-- v24：管理员分工——学校管理员 / 系统管理员
--
-- 原来 ADMIN 一个人既管业务（知识库、答疑、反馈、统计）又管系统
-- （账号、权限、日志、接入）。实际使用中这两类人不是同一批：
-- 教务/校办的人管内容，不该能改权限；信息中心的人管系统，也不该天天审文档。
--
-- 两个角色权限互补、没有重叠（除基础问答权限）：
--   SCHOOL_ADMIN（学校管理员）：内容与业务
--   SYSTEM_ADMIN（系统管理员）：账号、权限、系统运行
--
-- ADMIN（超级管理员）保留，仍是全部权限，只作技术兜底，不该日常使用。
-- 与 init.sql 同步。可重复执行。
-- =============================================================

INSERT INTO roles (name, label, builtin, description) VALUES
    ('SCHOOL_ADMIN', '学校管理员', 1,
     '业务管理：知识库、部门答疑、意见反馈、数据统计、评价看板、办事导航、部门成员')
ON CONFLICT DO NOTHING;

INSERT INTO roles (name, label, builtin, description) VALUES
    ('SYSTEM_ADMIN', '系统管理员', 1,
     '系统管理：账号与权限、角色维护、部门结构、操作日志、系统状态、数据库接入、检索调试')
ON CONFLICT DO NOTHING;

-- 学校管理员：知识库全套（含重建索引/摘要/缓存）、答疑、反馈、统计、评价看板、
-- 导航维护、部门成员查看与调整。没有权限配置、账号管理、系统状态与日志。
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit',
    'knowledge:view', 'knowledge:upload', 'knowledge:review', 'knowledge:delete',
    'knowledge:reindex', 'knowledge:summary', 'knowledge:cache',
    'pending:answer',
    'stats:view', 'feedback:view', 'feedback:handle',
    'nav:manage',
    'dept:view', 'dept:member',
    'user:view')
WHERE r.name = 'SCHOOL_ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- 系统管理员：账号、角色、权限、部门结构、日志、系统状态、数据库接入、检索调试。
-- 知识库只给「看一眼」和「排障追踪」，不给上传/审核/删除这些内容动作。
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit',
    'knowledge:view', 'knowledge:trace',
    'log:view', 'system:view', 'integration:manage',
    'user:view', 'user:manage', 'user:reset-password',
    'role:manage', 'permission:manage', 'permission:assign',
    'dept:manage')
WHERE r.name = 'SYSTEM_ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;
