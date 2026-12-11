-- ============================================================
-- V26：部门别名（图谱构建时把导航里的口头叫法对齐到正式部门）
--
-- 背景：navigation.department 是自由文本，常见「后勤管理处」这种简称，
-- 与 departments.name「后勤保障与安全保卫处」对不上，图谱就少一条边。
-- 别名表让这种对齐变成可维护的数据，而不是散在代码里的 if。
-- 幂等脚本，可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS department_alias (
    id            BIGSERIAL PRIMARY KEY,
    -- 导航/文档里出现的叫法
    alias         VARCHAR(100) NOT NULL,
    -- 对应的正式部门
    department_id BIGINT       NOT NULL REFERENCES departments (id) ON DELETE CASCADE,
    create_time   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_department_alias ON department_alias (alias);
CREATE INDEX IF NOT EXISTS idx_department_alias_dept ON department_alias (department_id);

-- 高置信别名：只收「同一机构的不同叫法」，不收需要人工确认的推测。
-- 「学生服务中心」「各学院辅导员办公室」暂不进表——它们和现有部门不是一一对应，
-- 图谱会给它们建独立节点并在重建结果里列为「未挂接」，交给管理员确认。
INSERT INTO department_alias (alias, department_id)
SELECT '后勤管理处', id FROM departments WHERE name = '后勤保障与安全保卫处'
ON CONFLICT (alias) DO NOTHING;

INSERT INTO department_alias (alias, department_id)
SELECT '学工处', id FROM departments WHERE name = '学生工作处'
ON CONFLICT (alias) DO NOTHING;
