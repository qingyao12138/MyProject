package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.Role;

@Mapper
public interface RoleMapper extends BaseMapper<Role> {

    /** 按角色名查 id（创建部门管理员时分配 DEPT_ADMIN 用） */
    @Select("SELECT id FROM roles WHERE name = #{name} LIMIT 1")
    Long selectIdByName(@Param("name") String name);
}
