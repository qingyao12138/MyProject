-- 演示人员种子（空库恢复用）
--
-- 前置：已执行 migrate-v13 / v14（部门）、v16（权限）、v18（角色中文名）、v19。
-- 本脚本幂等：按 username / code 判重，重复执行不会产生重复账号。
--
-- 演示密码：
--   admin                    由 scripts/reset-admin.sh 生成随机密码（本脚本先给占位）
--   其他教职工（Campus#2026）  reviewer1 / teacher1 / teacher2 / auditor1 / jwc_admin / jwc_admin2
--   学生（123456）             zhangsan / lisi
-- 这些都是本地演示账号，校园正式上线前必须改密或删除。

-- 0) 补齐外部库接入权限点（v16 没包含，init.sql 里有；空库手工恢复时容易漏）
INSERT INTO permissions (code, name, module, description, sort)
VALUES ('integration:manage', '数据库接入', 'admin',
        '启用数据库接入，并把业务库数据导入知识库（仅管理员）', 95)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.name = 'ADMIN' AND p.code = 'integration:manage'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- 1) 人员
INSERT INTO users (username, password, student_number, email, status, department_id) VALUES
    ('admin',      '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1, NULL),
    ('reviewer1',  '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1, NULL),
    ('teacher1',   '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1, NULL),
    ('teacher2',   '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1, NULL),
    ('auditor1',   '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1, NULL),
    ('jwc_admin',  '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1,
        (SELECT id FROM departments WHERE name = '教务处' AND deleted = 0)),
    ('jwc_admin2', '$2b$10$MZbZTePWI1z4uk1D6zAY3ehZdT4CZwQPjQ2ey1WNxVNEGyG/GJT.W', NULL, NULL, 1,
        (SELECT id FROM departments WHERE name = '教务处' AND deleted = 0)),
    ('zhangsan',   '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '20230001', 'zhangsan@example.com', 1, NULL),
    ('lisi',       '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iKTVKIUi', '20230002', 'lisi@example.com', 1, NULL)
ON CONFLICT (username) DO NOTHING;

-- 2) 已存在的账号补部门（重复执行时保持正确归属）
UPDATE users SET department_id = (
    SELECT id FROM departments WHERE name = '教务处' AND deleted = 0
)
WHERE username IN ('jwc_admin', 'jwc_admin2') AND department_id IS NULL;

-- 3) 岗位
INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM (VALUES
    ('admin', 'ADMIN'),
    ('reviewer1', 'REVIEWER'),
    ('teacher1', 'TEACHER'),
    ('teacher2', 'TEACHER'),
    ('auditor1', 'AUDITOR'),
    ('jwc_admin', 'DEPT_ADMIN'),
    ('jwc_admin2', 'DEPT_ADMIN'),
    ('zhangsan', 'STUDENT'),
    ('lisi', 'STUDENT')
) AS m(username, role_name)
JOIN users u ON u.username = m.username
JOIN roles r ON r.name = m.role_name
WHERE NOT EXISTS (
    SELECT 1 FROM user_roles ur WHERE ur.user_id = u.id AND ur.role_id = r.id
);
