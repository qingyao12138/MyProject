package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Delete;
import org.example.demo.entity.UserPermission;

@Mapper
public interface UserPermissionMapper extends BaseMapper<UserPermission> {

    /** 账号权限改为「整组替换」：先清空再写入，避免残留导致的有效权限与页面不一致 */
    @Delete("DELETE FROM user_permissions WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);
}
