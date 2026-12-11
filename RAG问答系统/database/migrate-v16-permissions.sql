-- =============================================================
-- v16：权限点模型（RBAC + 账号级授予/收回）
--
-- 背景：v15 之前权限是"角色写死在代码里"——SecurityConfig 用 hasRole 判断，
-- 新增一个角色或调整一条边界都要改代码、重新编译部署。本次把权限抽象成
-- 权限点（permission code），角色持有权限集，账号可以在此之上单独授予或收回，
-- 鉴权链每次请求读取有效权限（PERM:xxx authority），改完立即生效。
--
-- 三张表：
--   permissions       权限点目录（系统内置，UI 只读）
--   role_permissions  角色 → 权限（页面可改，对应"角色权限预设"）
--   user_permissions  账号级例外（granted=1 额外授予 / 0 从角色继承中收回）
--
-- 有效权限 = (角色权限 ∪ 账号授予) − 账号收回；ADMIN 角色始终拥有全部权限，
-- 防止误配置把系统锁死。
-- =============================================================

CREATE TABLE IF NOT EXISTS permissions (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(64) NOT NULL,
    module VARCHAR(32) NOT NULL,
    description VARCHAR(255),
    sort INT DEFAULT 0,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS role_permissions (
    id BIGSERIAL PRIMARY KEY,
    role_id BIGINT NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id BIGINT NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    CONSTRAINT uk_role_permission UNIQUE (role_id, permission_id)
);

CREATE TABLE IF NOT EXISTS user_permissions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission_id BIGINT NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    granted INT NOT NULL DEFAULT 1,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_permission UNIQUE (user_id, permission_id)
);

CREATE INDEX IF NOT EXISTS idx_user_permissions_user ON user_permissions(user_id);

-- -------------------------------------------------------------
-- 权限点目录（code 一旦发布不要改名：代码里的 @PreAuthorize / SecurityConfig
-- 与前端菜单都按 code 匹配；改名等于悄悄收回权限）
-- -------------------------------------------------------------
INSERT INTO permissions (code, name, module, description, sort) VALUES
    ('chat:ask',          '智能问答',     'chat',      '提问并获得基于知识库的回答', 10),
    ('chat:history',      '问答历史',     'chat',      '查看自己的历史会话与消息', 20),
    ('memory:view',       '长期记忆',     'chat',      '查看与管理自己的长期记忆', 30),
    ('feedback:submit',   '提交反馈',     'chat',      '提交用户反馈与答案评价', 40),
    ('nav:view',          '办事导航',     'chat',      '查看办事流程导航', 50),
    ('pending:submit',    '提交未解答',   'chat',      '把没答上来的问题提交给部门', 60),
    ('knowledge:view',    '查看知识库',   'knowledge', '查看文档列表与详情', 70),
    ('knowledge:upload',  '上传资料',     'knowledge', '上传文档（默认进入待审核）', 80),
    ('knowledge:review',  '审核文档',     'knowledge', '通过、拒绝、下架文档', 90),
    ('knowledge:delete',  '删除文档',     'knowledge', '删除文档及其分块（不可恢复）', 100),
    ('knowledge:manage',  '知识库运维',   'knowledge', '重建索引、清缓存、重算摘要', 110),
    ('pending:answer',    '部门答疑',     'pending',   '回答待解答问题并沉淀入知识库', 120),
    ('stats:view',        '数据统计',     'ops',       '查看问答量与检索统计', 130),
    ('feedback:view',     '评价看板',     'ops',       '查看答案评价、缺口清单、差评明细', 140),
    ('feedback:handle',   '处理反馈',     'ops',       '把用户反馈标记为已处理', 150),
    ('log:view',          '操作日志',     'ops',       '查看审计日志（含操作人与 IP）', 160),
    ('system:view',       '系统状态',     'ops',       '查看组件健康与运行时指标', 170),
    ('nav:manage',        '导航维护',     'admin',     '增删改办事导航条目', 180),
    ('dept:manage',       '部门管理',     'admin',     '部门增删改与部门管理员账号', 190),
    ('user:manage',       '用户管理',     'admin',     '账号创建、启用禁用、重置密码', 200),
    ('permission:manage', '权限配置',     'admin',     '修改角色与账号的权限', 210)
ON CONFLICT (code) DO UPDATE
    SET name = EXCLUDED.name,
        module = EXCLUDED.module,
        description = EXCLUDED.description,
        sort = EXCLUDED.sort;

-- -------------------------------------------------------------
-- 角色默认权限（与 v15 时代码里写死的行为完全一致，保证升级后无感）
-- -------------------------------------------------------------
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit')
WHERE r.name = 'STUDENT'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit',
    'knowledge:view', 'knowledge:upload')
WHERE r.name = 'TEACHER'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit',
    'knowledge:view', 'knowledge:upload', 'knowledge:review')
WHERE r.name = 'REVIEWER'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit',
    'knowledge:view', 'knowledge:upload', 'knowledge:review', 'pending:answer')
WHERE r.name = 'DEPT_ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'chat:ask', 'chat:history', 'memory:view', 'feedback:submit', 'nav:view', 'pending:submit',
    'stats:view', 'feedback:view', 'log:view', 'system:view')
WHERE r.name = 'AUDITOR'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- ADMIN 授予全部：数据库层面也写全（代码里另有兜底，见 PermissionServiceImpl）
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;
