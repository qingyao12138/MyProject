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
            <if test="keyword != null and keyword != ''">
              AND u.username LIKE CONCAT('%', #{keyword}, '%')
            </if>
            <if test="role != null and role != ''">
              AND r.name = #{role}
            </if>
            </script>
            """)
    long countUserPage(@Param("keyword") String keyword, @Param("role") String role);

    /** 某角色的启用账号数（保护最后一个超级管理员不被禁用） */
    @Select("""
            SELECT count(*) FROM users u
            INNER JOIN user_roles ur ON ur.user_id = u.id
            INNER JOIN roles r ON r.id = ur.role_id AND r.name = #{role}
            WHERE u.deleted = 0 AND u.status = 1
            """)
    long countActiveByRole(@Param("role") String role);
}
