package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.User;

import java.util.List;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    @Select("SELECT r.name FROM roles r INNER JOIN user_roles ur ON r.id = ur.role_id WHERE ur.user_id = #{userId}")
    List<String> selectRoleNamesByUserId(Long userId);

    /**
     * 用户管理分页（联表角色/部门）。分页与筛选下推 SQL：
     * 用户量级未来到几千时内存过滤会变慢，这里一次写对。
     */
    @Select("""
            <script>
            SELECT u.id, u.username, u.student_number AS studentNumber, u.email,
                   u.status, u.create_time AS createTime,
                   u.department_id AS departmentId,
                   d.name AS departmentName,
                   r.name AS roleName,
                   r.label AS roleLabel
            FROM users u
            LEFT JOIN user_roles ur ON ur.user_id = u.id
            LEFT JOIN roles r ON r.id = ur.role_id
            LEFT JOIN departments d ON d.id = u.department_id
            WHERE u.deleted = 0
            -- 超级管理员不出现在用户列表：它只能由初始部署创建，
            -- 界面上既不能新增也不能改角色，放进列表只会诱发误操作
            AND NOT EXISTS (
                SELECT 1 FROM user_roles urx
                JOIN roles rx ON rx.id = urx.role_id
                WHERE urx.user_id = u.id AND rx.name = 'ADMIN'
            )
            <if test="keyword != null and keyword != ''">
              AND u.username LIKE CONCAT('%', #{keyword}, '%')
            </if>
            <if test="role != null and role != ''">
              AND r.name = #{role}
            </if>
            ORDER BY u.id DESC
            LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<org.example.demo.vo.UserVO> selectUserPage(@Param("keyword") String keyword,
                                                    @Param("role") String role,
                                                    @Param("size") int size,
                                                    @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(DISTINCT u.id)
            FROM users u
            LEFT JOIN user_roles ur ON ur.user_id = u.id
            LEFT JOIN roles r ON r.id = ur.role_id
            WHERE u.deleted = 0
            AND NOT EXISTS (
                SELECT 1 FROM user_roles urx
                JOIN roles rx ON rx.id = urx.role_id
                WHERE urx.user_id = u.id AND rx.name = 'ADMIN'
            )
            <if test="keyword != null and keyword != ''">
              AND u.username LIKE CONCAT('%', #{keyword}, '%')
            </if>
            <if test="role != null and role != ''">
              AND r.name = #{role}
            </if>
            </script>
            """)
    long countUserPage(@Param("keyword") String keyword, @Param("role") String role);

    /** 某角色当前账号数：学校管理员 / 系统管理员各有 3 个名额上限 */
    @Select("""
            SELECT count(DISTINCT u.id)
            FROM users u
            JOIN user_roles ur ON ur.user_id = u.id
            JOIN roles r ON r.id = ur.role_id
            WHERE u.deleted = 0 AND r.name = #{role}
            """)
    long countByRole(@Param("role") String role);

    /**
     * 某部门下的全部账号（不限角色：部门里可能有多个管理员，也可能挂了教师账号）。
     * 禁用账号一并返回——它们仍占着部门归属，管理员需要看到才能决定是否移出。
     */
    @Select("""
            SELECT u.id, u.username, u.status, u.create_time AS createTime,
                   u.department_id AS departmentId, d.name AS departmentName,
                   r.name AS roleName, COALESCE(r.label, r.name) AS roleLabel
            FROM users u
            LEFT JOIN user_roles ur ON ur.user_id = u.id
            LEFT JOIN roles r ON r.id = ur.role_id
            LEFT JOIN departments d ON d.id = u.department_id
            WHERE u.department_id = #{departmentId} AND u.deleted = 0
            ORDER BY r.name, u.id
            """)
    List<org.example.demo.vo.DepartmentAccountVO> selectDepartmentAccounts(
            @Param("departmentId") Long departmentId);

    /**
     * 可绑定到本部门的候选账号：当前不在此部门、且不是超级管理员的账号。
     * 已经属于别的部门的也会列出来（绑定 = 转移），界面上会标出原部门。
     */
    @Select("""
            <script>
            SELECT u.id, u.username, u.status, u.create_time AS createTime,
                   u.department_id AS departmentId, d.name AS departmentName,
                   r.name AS roleName, COALESCE(r.label, r.name) AS roleLabel
            FROM users u
            LEFT JOIN user_roles ur ON ur.user_id = u.id
            LEFT JOIN roles r ON r.id = ur.role_id
            LEFT JOIN departments d ON d.id = u.department_id
            WHERE u.deleted = 0
            -- 超级管理员不出现在用户列表：它只能由初始部署创建，
            -- 界面上既不能新增也不能改角色，放进列表只会诱发误操作
            AND NOT EXISTS (
                SELECT 1 FROM user_roles urx
                JOIN roles rx ON rx.id = urx.role_id
                WHERE urx.user_id = u.id AND rx.name = 'ADMIN'
            )
              AND (u.department_id IS NULL OR u.department_id != #{departmentId})
              AND r.name != 'ADMIN'
            <if test="keyword != null and keyword != ''">
              AND u.username LIKE CONCAT('%', #{keyword}, '%')
            </if>
            ORDER BY u.department_id NULLS FIRST, u.id DESC
            LIMIT 50
            </script>
            """)
    List<org.example.demo.vo.DepartmentAccountVO> selectDepartmentCandidates(
            @Param("departmentId") Long departmentId,
            @Param("keyword") String keyword);

    /**
     * 设置账号的部门归属。解绑时 departmentId 传 null——MyBatis-Plus 的
     * updateById 默认忽略 null 字段，写不进去，所以单独写一条 UPDATE。
     */
    @org.apache.ibatis.annotations.Update("""
            UPDATE users SET department_id = #{departmentId}
            WHERE id = #{userId} AND deleted = 0
            """)
    int updateDepartment(@Param("userId") Long userId,
                         @Param("departmentId") Long departmentId);

    /** 某角色的启用账号数（保护最后一个超级管理员不被禁用） */
    @Select("""
            SELECT count(*) FROM users u
            INNER JOIN user_roles ur ON ur.user_id = u.id
            INNER JOIN roles r ON r.id = ur.role_id AND r.name = #{role}
            WHERE u.deleted = 0 AND u.status = 1
            """)
    long countActiveByRole(@Param("role") String role);
}
