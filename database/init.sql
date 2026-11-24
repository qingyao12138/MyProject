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
    name VARCHAR(20) NOT NULL
);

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
INSERT INTO roles (name) VALUES ('STUDENT');
INSERT INTO roles (name) VALUES ('TEACHER');
INSERT INTO roles (name) VALUES ('ADMIN');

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
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_departments_name ON departments(name) WHERE deleted = 0;

INSERT INTO roles (name)
SELECT 'DEPT_ADMIN'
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
INSERT INTO departments (name, contact) VALUES
    ('化学与化工学院', NULL), ('计算机学院', NULL), ('教育科学学院', NULL),
    ('马克思主义学院', NULL), ('美术学院', NULL), ('数学与统计学院', NULL),
    ('体育学院', NULL), ('文学与传播学院', NULL), ('物理与电子工程学院', NULL),
    ('音乐学院', NULL), ('于右任书法学院', NULL), ('地理与环境学院', NULL),
    ('设计学院', NULL), ('秦都书院', NULL),
    ('党政办公室', NULL), ('教务处', NULL), ('科学研究处', NULL),
    ('人事处', NULL), ('财务与资产管理处', NULL), ('后勤保障与安全保卫处', NULL),
    ('基建处', NULL), ('审计处', NULL), ('发展规划与社会合作处', NULL),
    ('国际交流处', NULL), ('离退休工作处', NULL), ('学生工作处', NULL),
    ('党委组织部', NULL), ('党委宣传部', NULL), ('党委统战部', NULL),
    ('工会委员会', NULL), ('团委', NULL), ('教学质量评估中心', NULL),
    ('招生办公室', NULL), ('就业指导中心', NULL), ('培训教育学院', NULL),
    ('图书馆', NULL),
    ('附属中学', NULL), ('基础教育集团', NULL)
ON CONFLICT (name) WHERE deleted = 0 DO NOTHING;


-- =============================================================
-- v14：部门种子修正（与 migrate-v14-department-fixes.sql 同步）
-- 官网 2026 年核实：补 12 个、改 2 名、合并 1 个，最终 49 个部门
-- =============================================================
INSERT INTO departments (name, contact) VALUES
    ('外国语学院', NULL), ('历史文化学院', NULL), ('经济与管理学院', NULL),
    ('纪委办公室', NULL), ('学科建设办公室', NULL), ('信息化建设办公室', NULL),
    ('实验室管理处', NULL), ('国有资产管理处', NULL), ('继续教育学院', NULL),
    ('档案馆', NULL), ('学报编辑部', NULL), ('附属小学', NULL)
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
INSERT INTO roles (name)
SELECT 'REVIEWER'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'REVIEWER');

INSERT INTO roles (name)
SELECT 'AUDITOR'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'AUDITOR');
