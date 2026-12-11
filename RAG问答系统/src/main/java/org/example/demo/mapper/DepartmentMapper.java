package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.Department;

import java.util.List;

@Mapper
public interface DepartmentMapper extends BaseMapper<Department> {

    /**
     * 部门列表 + 统计（文档数、待解答数），供部门管理页与提交下拉用。
     * 统计只算 status=0 的待解答与未删除文档——这是管理员最关心的两个数字。
     */
    @Select("""
            SELECT d.id            AS id,
                   d.name          AS name,
                   d.contact       AS contact,
                   d.category      AS category,
                   (SELECT count(*) FROM documents doc
                     WHERE doc.department_id = d.id AND doc.deleted = 0) AS documentCount,
                   (SELECT count(*) FROM pending_questions p
                     WHERE p.status = 0
                       AND (p.chosen_department_id = d.id
                            OR (p.chosen_department_id IS NULL AND p.suggested_department_id = d.id)))
                       AS pendingCount
            FROM departments d
            WHERE d.deleted = 0
            ORDER BY CASE d.category
                         WHEN 'PARTY' THEN 1
                         WHEN 'ADMIN' THEN 2
                         WHEN 'TEACHING' THEN 3
                         WHEN 'SUPPORT' THEN 4
                         WHEN 'AFFILIATED' THEN 5
                         WHEN 'ENTERPRISE' THEN 6
                         ELSE 7
                     END,
                     d.id
            """)
    List<org.example.demo.vo.DepartmentVO> selectWithStats();

    /** 部门管理员账号（每个部门理论一个，返回第一个用于展示） */
    @Select("""
            SELECT u.username FROM users u
            INNER JOIN user_roles ur ON ur.user_id = u.id
            INNER JOIN roles r ON r.id = ur.role_id AND r.name = 'DEPT_ADMIN'
            WHERE u.department_id = #{departmentId} AND u.deleted = 0 AND u.status = 1
            LIMIT 1
            """)
    String selectAdminName(@Param("departmentId") Long departmentId);

    /** 部门管理员账号数量（一部门可多个，前端展示「等 N 个」） */
    @Select("""
            SELECT count(*) FROM users u
            INNER JOIN user_roles ur ON ur.user_id = u.id
            INNER JOIN roles r ON r.id = ur.role_id AND r.name = 'DEPT_ADMIN'
            WHERE u.department_id = #{departmentId} AND u.deleted = 0 AND u.status = 1
            """)
    Long countAdmins(@Param("departmentId") Long departmentId);
}
