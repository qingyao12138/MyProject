-- v19：部门管理员可删除本部门文档
--
-- 背景：requireDocumentPermission 早已按「部门归属」限制删除范围，
-- 但 DEPT_ADMIN 的权限预设里漏了 knowledge:delete，导致部门管理员
-- 上传错文件后自己删不掉，只能找超管。这里补齐，删除范围仍由
-- Service 层限定在本部门（历史爬取文档 department_id 为 NULL，不可删）。
--
-- 幂等：重复执行不会重复插入。

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'knowledge:delete'
WHERE r.name = 'DEPT_ADMIN'
ON CONFLICT ON CONSTRAINT uk_role_permission DO NOTHING;
