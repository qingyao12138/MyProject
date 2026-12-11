-- v22：权限点细分
--
-- 背景：原来有四个「一个点管一大片」的粗粒度权限，配置角色时只能全给或全不给：
--   knowledge:manage  重建索引 + 重算摘要 + 清缓存 三件事捆在一起
--   user:manage       看账号列表 / 新建 / 改角色 / 启停 / 重置密码 全归它
--   permission:manage 角色增删改 + 角色权限矩阵 + 账号单独授权 全归它
--   dept:manage       部门增删改 + 成员名单查看 + 成员调整 全归它
-- 这里按「看 / 改 / 危险操作」拆开，让"只读审计员""只授账号权限的人"这类
-- 中间态角色能被配出来。
--
-- 幂等：新增权限点用 ON CONFLICT DO NOTHING，重复执行不会重复插入。
-- 兼容：拆分前已持有旧权限点的角色，自动补齐对应的新权限点；旧点随后删除。

-- ---------- 1. 新增权限点 ----------
INSERT INTO permissions (code, name, module, description, sort) VALUES
    ('knowledge:reindex', '重建索引', 'knowledge', '重建分块向量与关键词索引（耗时，期间检索会变慢）', 111),
    ('knowledge:summary', '重算摘要', 'knowledge', '批量重算文档摘要', 112),
    ('knowledge:cache',   '清理缓存', 'knowledge', '清空问答链路的检索缓存', 113),
    ('knowledge:trace',   '检索调试', 'knowledge', '检索链路追踪，评测与排障定位用', 114),
    ('dept:view',         '查看部门成员', 'admin', '查看部门清单与部门内账号名单', 185),
    ('dept:member',       '调整部门成员', 'admin', '把账号加入或移出部门', 188),
    ('user:view',         '查看账号',   'admin', '查看账号列表与基本信息', 195),
    ('user:reset-password', '重置密码', 'admin', '给账号重置登录密码', 202),
    ('role:manage',       '角色维护',   'admin', '新建、改名、删除角色', 205),
    ('permission:assign', '账号权限',   'admin', '给单个账号额外授予或收回权限', 215)
ON CONFLICT (code) DO NOTHING;

-- ---------- 2. 老权限的持有者补齐新权限（拆分不降级） ----------
-- knowledge:manage -> 重建索引 / 重算摘要 / 清理缓存
INSERT INTO role_permissions (role_id, permission_id)
SELECT rp.role_id, p.id
FROM role_permissions rp
JOIN permissions old ON old.id = rp.permission_id AND old.code = 'knowledge:manage'
CROSS JOIN permissions p
WHERE p.code IN ('knowledge:reindex', 'knowledge:summary', 'knowledge:cache', 'knowledge:trace')
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- permission:manage -> 角色维护（原来角色增删改也在它名下）
INSERT INTO role_permissions (role_id, permission_id)
SELECT rp.role_id, p.id
FROM role_permissions rp
JOIN permissions old ON old.id = rp.permission_id AND old.code = 'permission:manage'
CROSS JOIN permissions p
WHERE p.code = 'role:manage'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- user:manage -> 查看账号 / 重置密码（原来这两件事也在它名下）
INSERT INTO role_permissions (role_id, permission_id)
SELECT rp.role_id, p.id
FROM role_permissions rp
JOIN permissions old ON old.id = rp.permission_id AND old.code = 'user:manage'
CROSS JOIN permissions p
WHERE p.code IN ('user:view', 'user:reset-password')
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- dept:manage -> 查看部门成员 / 调整部门成员
INSERT INTO role_permissions (role_id, permission_id)
SELECT rp.role_id, p.id
FROM role_permissions rp
JOIN permissions old ON old.id = rp.permission_id AND old.code = 'dept:manage'
CROSS JOIN permissions p
WHERE p.code IN ('dept:view', 'dept:member')
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- 超级管理员补全新增的权限点：代码里 ADMIN 恒有全部，但角色矩阵/统计按表读，
-- 表里缺行会让「权限数」少一截
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- ---------- 3. 删除被拆掉的旧权限点（关联的角色授权随之级联删除） ----------
DELETE FROM permissions WHERE code = 'knowledge:manage';
