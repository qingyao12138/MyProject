-- =============================================================
-- v12：部门权限分化 + 待解答问题流转（2026-11-24）
--
-- 背景：学校各部门需要一个专属管理员账号——学生的问题被拒答后
-- 可提交给相关部门解答，管理员的回答直接进知识库；部门管理员
-- 同时负责上传本部门的文件（文档带部门归属标记，全校共享检索）。
--
-- 幂等：所有语句可重复执行（IF NOT EXISTS / WHERE NOT EXISTS）
-- =============================================================

-- 1. 部门表
CREATE TABLE IF NOT EXISTS departments (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    contact VARCHAR(100),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_departments_name ON departments(name) WHERE deleted = 0;

-- 2. 部门管理员角色（与 STUDENT/TEACHER/ADMIN 并列）
INSERT INTO roles (name)
SELECT 'DEPT_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'DEPT_ADMIN');

-- 3. 用户归属部门（DEPT_ADMIN 必填；其他角色为 NULL）
ALTER TABLE users ADD COLUMN IF NOT EXISTS department_id BIGINT REFERENCES departments(id);

-- 4. 文档归属部门（部门管理员上传时自动打标；历史爬取文档为 NULL）
ALTER TABLE documents ADD COLUMN IF NOT EXISTS department_id BIGINT REFERENCES departments(id);
CREATE INDEX IF NOT EXISTS idx_documents_department ON documents(department_id);

-- 5. 待解答问题（拒答问题的流转单）
CREATE TABLE IF NOT EXISTS pending_questions (
    id BIGSERIAL PRIMARY KEY,
    -- 提问学生（匿名拒答场景也应有 userId；为 NULL 的历史数据保留兼容）
    user_id BIGINT REFERENCES users(id),
    session_id VARCHAR(64),
    -- 关联那一轮拒答的 chat_history 记录，前端从 ChatVO.id 拿到
    history_id BIGINT,
    question TEXT NOT NULL,
    -- 系统建议部门：拒答时从低置信候选分块的文档部门里取频次最高者（可为空）
    suggested_department_id BIGINT REFERENCES departments(id),
    -- 学生提交时自选的部门：NULL = 交给公共池（任何部门可认领）
    chosen_department_id BIGINT REFERENCES departments(id),
    -- 0=待解答 1=已解答 2=已关闭（无效/重复）
    status INT DEFAULT 0,
    answer TEXT,
    answered_by BIGINT REFERENCES users(id),
    answered_at TIMESTAMP,
    -- 回答入库后生成的文档 id（便于溯源：这条知识是哪次答疑沉淀的）
    document_id BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_pending_status ON pending_questions(status);
CREATE INDEX IF NOT EXISTS idx_pending_dept ON pending_questions(chosen_department_id, status);
CREATE INDEX IF NOT EXISTS idx_pending_user ON pending_questions(user_id);

-- 6. 存量库：给已有部门管理员的角色关系兜底（无数据时为空操作）
-- 说明：部门管理员账号由超级管理员通过 /api/departments/{id}/admin 创建，
-- 创建时写入 user_roles；这里不需要种子数据。
