-- 启用pgvector扩展
CREATE EXTENSION IF NOT EXISTS vector;

-- 启用三元组相似度扩展（混合检索的关键词通道使用）
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 用户表
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    student_number VARCHAR(20),
    email VARCHAR(100),
    status INT DEFAULT 1,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT DEFAULT 0
);

-- 角色表
CREATE TABLE roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(20) NOT NULL,
    -- 中文名与内置标记（v18）：自定义角色可改中文名；内置角色不可删、不可改名
    label VARCHAR(30),
    builtin INTEGER NOT NULL DEFAULT 0,
    description VARCHAR(200),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_roles_name ON roles(name);

-- 用户角色关系表
CREATE TABLE user_roles (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    role_id BIGINT NOT NULL REFERENCES roles(id)
);

-- 文档信息表
CREATE TABLE documents (
    id BIGSERIAL PRIMARY KEY,
    filename VARCHAR(255) NOT NULL,
    source VARCHAR(255),
    status INT DEFAULT 0,
    uploader_id BIGINT REFERENCES users(id),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT DEFAULT 0
);

-- 文档分块表（RAG核心）
CREATE TABLE document_chunks (
    id BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES documents(id),
    content TEXT NOT NULL,
    page_num INT,
    embedding vector(1024),
    -- 关键词通道的倒排索引：入库时由应用层用 jieba 切好词、空格连接后写入，
    -- PostgreSQL 的 simple 配置不认中文，直接 to_tsvector(content) 只会得到一整个词。
    content_tsv tsvector,
    -- 所属父块。子块负责召回（语义集中），父块负责提供上下文（整章 / 整段）。
    -- 为空时窗口扩展退回「按 id 取前后相邻块」，所以这一列允许为空。
    parent_id BIGINT
);

-- 父块表：检索以子块为单位，生成以父块为单位。
-- 单独建表而不是给 document_chunks 加 level 列，是因为检索层有十余条 SQL 直接查分块表，
-- 混进去要逐条加 level 过滤，漏一处父块就会被当正文召回。
CREATE TABLE document_parents (
    id BIGSERIAL PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES documents(id),
    parent_index INT NOT NULL,
    content TEXT NOT NULL,
    chapter VARCHAR(300),
    first_chunk_id BIGINT NOT NULL,
    chunk_count INT NOT NULL,
    char_count INT NOT NULL
);

-- 聊天历史表
CREATE TABLE chat_history (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    session_id VARCHAR(64),
    question TEXT NOT NULL,
    answer TEXT,
    sources TEXT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 办事导航表
CREATE TABLE navigation (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    steps TEXT,
    materials TEXT,
    department VARCHAR(100),
    contact VARCHAR(100),
    source VARCHAR(255),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT DEFAULT 0
);

-- 高频问答沉淀的导航卡片候选（v23，见 migrate-v23-nav-candidates.sql）
CREATE TABLE IF NOT EXISTS nav_candidate (
    id BIGSERIAL PRIMARY KEY,
    cluster_key VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    steps TEXT,
    materials TEXT,
    department VARCHAR(100),
    contact VARCHAR(100),
    sample_questions TEXT,
    ask_count INT NOT NULL DEFAULT 0,
    session_count INT NOT NULL DEFAULT 0,
    status INT NOT NULL DEFAULT 0,
    nav_id BIGINT,
    reviewer_id BIGINT,
    review_time TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_nav_candidate_cluster UNIQUE (cluster_key)
);
CREATE INDEX IF NOT EXISTS idx_nav_candidate_status ON nav_candidate (status);

-- 用户反馈表
CREATE TABLE feedback (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    question TEXT,
    type VARCHAR(50),
    status INT DEFAULT 0,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 操作日志表
CREATE TABLE operation_log (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    operation VARCHAR(255),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 创建索引
CREATE INDEX idx_users_username ON users(username);
CREATE INDEX idx_documents_filename ON documents(filename);
CREATE INDEX idx_document_chunks_document_id ON document_chunks(document_id);
CREATE INDEX idx_chat_history_user_id ON chat_history(user_id);

-- 父子块：命中子块后按 parent_id 取父块；回填时按 (document_id, first_chunk_id) 定位归属，
-- 缺这个复合索引会让回填退化成「每块扫一遍父表」，10 万块的迁移要跑几十分钟
CREATE INDEX idx_document_chunks_parent ON document_chunks(parent_id);
CREATE INDEX idx_document_parents_document ON document_parents(document_id);
CREATE INDEX idx_document_parents_doc_first ON document_parents(document_id, first_chunk_id);

-- 会话内按时间取上下文
CREATE INDEX idx_chat_history_session ON chat_history(user_id, session_id, create_time);

-- HNSW向量索引
CREATE INDEX idx_document_chunks_embedding ON document_chunks
USING hnsw (embedding vector_cosine_ops)
WITH (m = 16, ef_construction = 200);

-- 关键词召回（倒排索引版）使用的 GIN 索引。
-- 注意：大批量导入时这个索引会显著拖慢写入（实测 100 行/秒）。正确做法是
-- 导入完成后再建索引，或者用 CREATE INDEX CONCURRENTLY 在线建。
CREATE INDEX idx_document_chunks_tsv ON document_chunks USING GIN(content_tsv);

-- 【已废弃，见 migrate-v10】曾为 content LIKE '%词%' 建的三元组索引。
-- 中文分词结果绝大多数是两个字，两字词没有完整三元组可用，索引直接退化成全表扫描；
-- 关键词通道改用 content_tsv 倒排后，全项目已无任何查询需要它（唯一一处
-- LIKE '【%' 是前缀匹配，trgm 也用不上）。新库不再创建，存量库由
-- database/migrate-v10-drop-unused-index.sql 删除。

-- 文档分块表说明：embedding 与 content 同表存储，向量召回与关键词召回共用同一批分块
COMMENT ON COLUMN document_chunks.embedding IS '分块向量，由 bge-m3 生成，与 content 同表存储，向量与关键词两路召回共用';

-- 插入初始角色数据
INSERT INTO roles (name, label, builtin, description) VALUES ('STUDENT', '学生', 1, '注册即得：问答、历史、办事导航、记忆、反馈');
INSERT INTO roles (name, label, builtin, description) VALUES ('TEACHER', '教师', 1, '学生能力 + 上传教学资料（需审核）');
INSERT INTO roles (name, label, builtin, description) VALUES ('ADMIN', '超级管理员', 1, '全部权限，不可编辑、不可删除');

-- 插入管理员账号。
-- 初始密码不写在本文件里（git 里能查到的密码等于公开）：部署者自己生成随机强密码，
-- 用下面任一方式得到 BCrypt hash 后替换 <hash> 并执行：
--   python -c "import bcrypt; print(bcrypt.hashpw(b'<密码>', bcrypt.gensalt()).decode())"
--   docker run --rm -v "$PWD:/build" -w /build maven:3.9-eclipse-temurin-21 \
--     mvn -q exec:java -Dexec.mainClass=... （或任意能调 BCryptPasswordEncoder 的脚本）
-- 首次登录后必须立即在「修改密码」里改掉。
-- 重置已有管理员：
--   UPDATE users SET password = '<hash>' WHERE username = 'admin';
INSERT INTO users (username, password, student_number, email, status)
VALUES ('admin', '$2b$10$ezMnKuSVgTB02mrApWAat.7eV5trzVpW.uh2ingnNwn6RLkQ069S2', NULL, 'admin@example.com', 1);

INSERT INTO user_roles (user_id, role_id) VALUES (1, 3);

-- =============================================================
-- v12：部门权限分化 + 待解答问题流转（与 migrate-v12-departments.sql 保持一致；
-- 本文件是空库全量路径，迁移文件是存量库升级路径，两边 DDL 必须同步）
-- =============================================================
CREATE TABLE IF NOT EXISTS departments (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    contact VARCHAR(100),
    -- 机构分类（v21）：PARTY 党群 / ADMIN 行政 / TEACHING 教学 / SUPPORT 教辅 /
    -- AFFILIATED 附属 / ENTERPRISE 校办企业，对应官网「机构设置」栏目
    category VARCHAR(20),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_departments_name ON departments(name) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_departments_category ON departments (category);

INSERT INTO roles (name, label, builtin, description)
SELECT 'DEPT_ADMIN', '部门管理员', 1, '本部门文档上传与待解答问题'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'DEPT_ADMIN');

ALTER TABLE users ADD COLUMN IF NOT EXISTS department_id BIGINT REFERENCES departments(id);

ALTER TABLE documents ADD COLUMN IF NOT EXISTS department_id BIGINT REFERENCES departments(id);
CREATE INDEX IF NOT EXISTS idx_documents_department ON documents(department_id);

CREATE TABLE IF NOT EXISTS pending_questions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    session_id VARCHAR(64),
    history_id BIGINT,
    question TEXT NOT NULL,
    suggested_department_id BIGINT REFERENCES departments(id),
    chosen_department_id BIGINT REFERENCES departments(id),
    status INT DEFAULT 0,
    answer TEXT,
    answered_by BIGINT REFERENCES users(id),
    answered_at TIMESTAMP,
    document_id BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_pending_status ON pending_questions(status);
CREATE INDEX IF NOT EXISTS idx_pending_dept ON pending_questions(chosen_department_id, status);
CREATE INDEX IF NOT EXISTS idx_pending_user ON pending_questions(user_id);

-- =============================================================
-- v13：咸阳师范学院真实部门种子（与 migrate-v13-department-seeds.sql 同步）
-- 来源：官网 39 个部门子站标题，整理为 38 个部门；管理员账号需在管理页逐个创建
-- =============================================================
INSERT INTO departments (name, contact, category) VALUES
    -- 教学机构（官网「教学机构」栏目）
    ('化学与化工学院', NULL, 'TEACHING'), ('计算机学院', NULL, 'TEACHING'),
    ('教育科学学院', NULL, 'TEACHING'), ('马克思主义学院', NULL, 'TEACHING'),
    ('美术学院', NULL, 'TEACHING'), ('数学与统计学院', NULL, 'TEACHING'),
    ('体育学院', NULL, 'TEACHING'), ('文学与传播学院', NULL, 'TEACHING'),
    ('物理与电子工程学院', NULL, 'TEACHING'), ('音乐学院', NULL, 'TEACHING'),
    ('于右任书法学院', NULL, 'TEACHING'), ('地理与环境学院', NULL, 'TEACHING'),
    ('设计学院', NULL, 'TEACHING'), ('秦都书院', NULL, 'TEACHING'),
    ('培训教育学院', NULL, 'TEACHING'),
    -- 党群机构
    ('党政办公室', NULL, 'PARTY'), ('学生工作处', NULL, 'PARTY'),
    ('党委组织部', NULL, 'PARTY'), ('党委宣传部', NULL, 'PARTY'),
    ('党委统战部', NULL, 'PARTY'), ('工会委员会', NULL, 'PARTY'), ('团委', NULL, 'PARTY'),
    -- 行政机构
    ('教务处', NULL, 'ADMIN'), ('科学研究处', NULL, 'ADMIN'), ('人事处', NULL, 'ADMIN'),
    ('财务与资产管理处', NULL, 'ADMIN'), ('后勤保障与安全保卫处', NULL, 'ADMIN'),
    ('基建处', NULL, 'ADMIN'), ('审计处', NULL, 'ADMIN'),
    ('发展规划与社会合作处', NULL, 'ADMIN'), ('国际交流处', NULL, 'ADMIN'),
    ('离退休工作处', NULL, 'ADMIN'), ('教学质量评估中心', NULL, 'ADMIN'),
    ('招生办公室', NULL, 'ADMIN'), ('就业指导中心', NULL, 'ADMIN'),
    -- 教辅与附属
    ('图书馆', NULL, 'SUPPORT'),
    ('附属中学', NULL, 'AFFILIATED'), ('基础教育集团', NULL, 'AFFILIATED')
ON CONFLICT (name) WHERE deleted = 0 DO NOTHING;


-- =============================================================
-- v14：部门种子修正（与 migrate-v14-department-fixes.sql 同步）
-- 官网 2026 年核实：补 12 个、改 2 名、合并 1 个，最终 49 个部门
-- =============================================================
INSERT INTO departments (name, contact, category) VALUES
    ('外国语学院', NULL, 'TEACHING'), ('历史文化学院', NULL, 'TEACHING'),
    ('经济与管理学院', NULL, 'TEACHING'), ('继续教育学院', NULL, 'TEACHING'),
    ('纪委办公室', NULL, 'PARTY'),
    ('学科建设办公室', NULL, 'ADMIN'), ('信息化建设办公室', NULL, 'ADMIN'),
    ('国有资产管理处', NULL, 'ADMIN'), ('学报编辑部', NULL, 'ADMIN'),
    ('实验室管理处', NULL, 'SUPPORT'), ('档案馆', NULL, 'SUPPORT'),
    ('附属小学', NULL, 'AFFILIATED')
ON CONFLICT (name) WHERE deleted = 0 DO NOTHING;

UPDATE departments SET name = '招生就业处', update_time = now()
WHERE name = '招生办公室' AND deleted = 0
  AND NOT EXISTS (SELECT 1 FROM departments WHERE name = '招生就业处' AND deleted = 0);

UPDATE departments SET name = '培训学院', update_time = now()
WHERE name = '培训教育学院' AND deleted = 0
  AND NOT EXISTS (SELECT 1 FROM departments WHERE name = '培训学院' AND deleted = 0);

UPDATE departments SET deleted = 1, update_time = now()
WHERE name = '就业指导中心' AND deleted = 0;

-- =============================================================
-- v15：角色体系补全（与 migrate-v15-roles.sql 同步）
-- 教师 TEACHER 启用；新增 审核员 REVIEWER、观察员 AUDITOR
-- =============================================================
INSERT INTO roles (name, label, builtin, description)
SELECT 'REVIEWER', '审核员', 1, '知识库审核、发布与下架'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'REVIEWER');

INSERT INTO roles (name, label, builtin, description)
SELECT 'AUDITOR', '观察员', 1, '只读：统计、评价看板、审计日志、系统状态'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'AUDITOR');

-- v24：管理员分工（与 migrate-v24-admin-split.sql 同步）
-- 学校管理员管内容与业务，系统管理员管账号与系统运行；ADMIN 保留为全量兜底。
INSERT INTO roles (name, label, builtin, description)
SELECT 'SCHOOL_ADMIN', '学校管理员', 1,
       '业务管理：知识库、部门答疑、意见反馈、数据统计、评价看板、办事导航、部门成员'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'SCHOOL_ADMIN');

INSERT INTO roles (name, label, builtin, description)
SELECT 'SYSTEM_ADMIN', '系统管理员', 1,
       '系统管理：账号与权限、角色维护、部门结构、操作日志、系统状态、数据库接入、检索调试'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'SYSTEM_ADMIN');

-- =============================================================
-- v16：权限点模型（与 migrate-v16-permissions.sql 同步）
-- permissions / role_permissions / user_permissions + 21 个权限点 + 6 角色默认映射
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
    'knowledge:view', 'knowledge:upload', 'knowledge:review', 'knowledge:delete', 'pending:answer')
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

-- v24：学校管理员 / 系统管理员默认权限（与 migrate-v24-admin-split.sql 一致）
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

-- =============================================================
-- v17：认证生命周期与上传完整性（与 migrate-v17-auth-upload.sql 同步）
-- users.token_version / documents.content_hash / 空文档下架
-- =============================================================


ALTER TABLE users ADD COLUMN IF NOT EXISTS token_version INT NOT NULL DEFAULT 0;

ALTER TABLE documents ADD COLUMN IF NOT EXISTS content_hash VARCHAR(64);
CREATE INDEX IF NOT EXISTS idx_documents_content_hash
    ON documents(content_hash) WHERE deleted = 0;

UPDATE documents d
SET status = 2,
    update_time = now()
WHERE d.status = 1
  AND d.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM document_chunks c WHERE c.document_id = d.id);

-- =============================================================
-- v20：数据库接入（与 migrate-v20-db-integration.sql 同步）
-- 单行开关 + 权限点 integration:manage
-- =============================================================

CREATE TABLE IF NOT EXISTS db_integration_settings (
    id INT PRIMARY KEY,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by BIGINT REFERENCES users(id),
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT db_integration_single_row CHECK (id = 1)
);

INSERT INTO db_integration_settings (id, enabled)
VALUES (1, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO permissions (code, name, module, description, sort) VALUES
    ('integration:manage', '数据库接入', 'admin',
     '启用数据库接入，并把业务库数据导入知识库（仅管理员）', 95)
ON CONFLICT (code) DO NOTHING;

-- =============================================================
-- v21：部门机构分类（与 migrate-v21-department-category.sql 同步）
-- 建表与种子已带 category；这段只处理「表是老结构建出来的」的场景
-- =============================================================
ALTER TABLE departments ADD COLUMN IF NOT EXISTS category VARCHAR(20);
CREATE INDEX IF NOT EXISTS idx_departments_category ON departments (category);

UPDATE departments SET category = 'TEACHING'
WHERE category IS NULL AND name IN (
    '文学与传播学院', '数学与统计学院', '物理与电子工程学院', '化学与化工学院',
    '历史文化学院', '地理与环境学院', '外国语学院', '马克思主义学院',
    '计算机学院', '体育学院', '美术学院', '于右任书法学院', '音乐学院',
    '教育科学学院', '经济与管理学院', '设计学院', '秦都书院',
    '培训学院', '培训教育学院', '继续教育学院');

UPDATE departments SET category = 'PARTY'
WHERE category IS NULL AND name IN (
    '党政办公室', '党委组织部', '党委宣传部', '党委统战部',
    '学生工作处', '工会委员会', '团委', '纪委办公室');

UPDATE departments SET category = 'ADMIN'
WHERE category IS NULL AND name IN (
    '教务处', '人事处', '科学研究处', '发展规划与社会合作处',
    '学科建设办公室', '财务与资产管理处', '审计处', '基建处',
    '后勤保障与安全保卫处', '国际交流处', '离退休工作处',
    '信息化建设办公室', '招生就业处', '招生办公室', '就业指导中心',
    '教学质量评估中心', '国有资产管理处', '学报编辑部');

UPDATE departments SET category = 'SUPPORT'
WHERE category IS NULL AND name IN ('图书馆', '档案馆', '实验室管理处');

UPDATE departments SET category = 'AFFILIATED'
WHERE category IS NULL AND name IN ('附属中学', '附属小学', '基础教育集团');

-- 兜底：未匹配名单的（如手工新增）归行政，并在通知里留痕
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

-- =============================================================
-- v22：权限点细分（与 migrate-v22-permissions-granular.sql 同步）
-- knowledge:manage 拆成 重建索引/重算摘要/清缓存；user:manage 拆出 查看账号/重置密码；
-- permission:manage 拆出 角色维护/账号权限；dept:manage 拆出 查看成员/调整成员
-- =============================================================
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

-- 超级管理员补全新增的权限点（角色矩阵按表统计权限数）
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;

-- 被拆掉的旧权限点
DELETE FROM permissions WHERE code = 'knowledge:manage';

-- =============================================================
-- V25：校园轻量知识图谱（GraphRAG 底座）
-- 与 migrate-v25-graph.sql 同步；空库初始化直接建表，存量库走迁移脚本。
-- =============================================================
CREATE TABLE IF NOT EXISTS graph_entity (
    id            BIGSERIAL PRIMARY KEY,
    type          VARCHAR(32)  NOT NULL,
    name          VARCHAR(255) NOT NULL,
    norm_key      VARCHAR(255) NOT NULL,
    department_id BIGINT,
    props         TEXT,
    create_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_graph_entity_type_name ON graph_entity (type, norm_key);
CREATE INDEX IF NOT EXISTS idx_graph_entity_norm ON graph_entity (norm_key);

CREATE TABLE IF NOT EXISTS graph_relation (
    id          BIGSERIAL PRIMARY KEY,
    source_id   BIGINT      NOT NULL REFERENCES graph_entity (id) ON DELETE CASCADE,
    target_id   BIGINT      NOT NULL REFERENCES graph_entity (id) ON DELETE CASCADE,
    relation    VARCHAR(48) NOT NULL,
    props       TEXT,
    weight      DOUBLE PRECISION NOT NULL DEFAULT 1,
    create_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_graph_relation_self CHECK (source_id <> target_id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_graph_relation_triple
    ON graph_relation (source_id, target_id, relation);
CREATE INDEX IF NOT EXISTS idx_graph_relation_source ON graph_relation (source_id);
CREATE INDEX IF NOT EXISTS idx_graph_relation_target ON graph_relation (target_id);

-- V26：部门别名（导航口头叫法 → 正式部门）
CREATE TABLE IF NOT EXISTS department_alias (
    id            BIGSERIAL PRIMARY KEY,
    alias         VARCHAR(100) NOT NULL,
    department_id BIGINT       NOT NULL REFERENCES departments (id) ON DELETE CASCADE,
    create_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_department_alias ON department_alias (alias);
CREATE INDEX IF NOT EXISTS idx_department_alias_dept ON department_alias (department_id);

-- =============================================================
-- 表注释统一放在 database/99z-comments.sql
-- 原因：document_summaries / document_tables 由后续挂载的迁移脚本创建，
-- 在本文件末尾 COMMENT 会因表还不存在而报错。99z 在所有脚本之后执行。
-- =============================================================
