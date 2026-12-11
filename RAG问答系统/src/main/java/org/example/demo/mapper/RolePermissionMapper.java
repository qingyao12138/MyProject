package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.dto.RolePermissionRow;
import org.example.demo.entity.RolePermission;

import java.util.List;

@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermission> {

    /**
     * 角色权限矩阵：一次查出全部角色的权限码（逗号拼接），前端按角色列渲染。
     * 比按角色逐个查省 5 次往返，且顺序由 sort 保证稳定。
     */
    @Select("""
            SELECT r.name AS role,
                   string_agg(p.code, ',' ORDER BY p.sort) AS codes
            FROM roles r
            LEFT JOIN role_permissions rp ON rp.role_id = r.id
            LEFT JOIN permissions p ON p.id = rp.permission_id
            GROUP BY r.id, r.name
            ORDER BY r.id
            """)
    List<RolePermissionRow> selectMatrix();

    /** 某角色当前权限码（重置/回显用） */
    @Select("""
            SELECT p.code FROM permissions p
            INNER JOIN role_permissions rp ON rp.permission_id = p.id
            INNER JOIN roles r ON r.id = rp.role_id
            WHERE r.name = #{role}
            ORDER BY p.sort
            """)
    List<String> selectCodesByRole(@Param("role") String role);
}
