-- =============================================================
-- v15：角色体系补全（2026-11-24）
--
-- 现有：STUDENT（注册）、TEACHER（预留未启用）、ADMIN（种子）、DEPT_ADMIN（v12）
-- 本轮启用/新增：
--   TEACHER  教师：问答 + 上传教学资料（待审核）+ 只读知识库
--   REVIEWER 审核员：知识库审核/发布/下架（不能删除），不管账号不管部门
--   AUDITOR  观察员：纯只读——统计/评价看板/审计日志/系统状态，零写权限
--
-- 账号来源：学生注册；其余角色由超级管理员在「用户管理」页创建
-- （部门管理员也可在部门管理页快捷创建）。
-- 幂等：WHERE NOT EXISTS。
-- =============================================================

INSERT INTO roles (name)
SELECT 'REVIEWER'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'REVIEWER');

INSERT INTO roles (name)
SELECT 'AUDITOR'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'AUDITOR');
