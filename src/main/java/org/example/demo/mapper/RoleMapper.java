package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.demo.entity.Role;

@Mapper
public interface RoleMapper extends BaseMapper<Role> {
}
