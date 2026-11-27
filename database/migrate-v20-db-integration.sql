-- =============================================================
-- v20：数据库接入
--
-- 背景：业务库（如教务、办事流程）里的数据要能进知识库参与检索。
-- 读库这件事交给独立的 JSON 导出器进程（数据库接入服务），
-- RAG 这边只负责「启用开关」和「把导出的 JSON 向量化入库」。
--
-- 两个东西：
--   db_integration_settings  单行开关（id 固定 1），管理员启用后才允许接入
--   permissions              新增权限点 integration:manage，默认只有 ADMIN 有
--
-- 为什么开关要落库：管理员在页面上开过一次，重启/重建容器后不该悄悄失效；
-- 也便于审计（updated_by / updated_at）。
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
