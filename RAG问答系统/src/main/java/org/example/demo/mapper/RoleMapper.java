package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.Role;
import org.example.demo.vo.RoleVO;

import java.util.List;

@Mapper
public interface RoleMapper extends BaseMapper<Role> {

    /** 按角色名查 id（创建部门管理员时分配 DEPT_ADMIN 用） */
    @Select("SELECT id FROM roles WHERE name = #{name} LIMIT 1")
    Long selectIdByName(@Param("name") String name);

    /**
     * 角色目录：带账号数与权限数，供「角色管理」页展示。
     * 内置角色排前面，自定义角色按 id 顺序排后面。
     */
    @Select("""
            SELECT r.name,
                   r.label,
                   r.builtin,
                   r.description,
                   (SELECT count(*) FROM user_roles ur WHERE ur.role_id = r.id) AS userCount,
                   (SELECT count(*) FROM role_permissions rp WHERE rp.role_id = r.id) AS permissionCount
            FROM roles r
            ORDER BY r.builtin DESC, r.id
            """)
    List<RoleVO> selectRoleCatalog();

    /** 角色名 → 中文名（权限矩阵、账号详情里复用，避免各处再写一份映射） */
    @Select("SELECT label FROM roles WHERE name = #{name} LIMIT 1")
    String selectLabelByName(@Param("name") String name);
}
