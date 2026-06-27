package com.xync.mapper;

import com.xync.pojo.User;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 管理员用户数据访问接口（User 表）
 * 
 * 提供管理员后台的用户管理功能，包括添加管理员、查询用户列表、搜索用户等
 */
@Mapper
public interface AdminUserMapper {
    
    /**
     * 添加管理员账户（role_id=2）
     * @param user 管理员用户信息
     * @return 影响的行数
     */
    @Insert("INSERT INTO user(username, password, phone, address, role_id, status) VALUES(#{username}, #{password}, #{phone}, #{address}, 2, 1)")
    int addAdmin(User user);

    /**
     * 查询所有用户列表（含角色名称，按 ID 降序）
     * @return 用户列表
     */
    @Select("SELECT u.*, r.role_name FROM user u LEFT JOIN role r ON u.role_id = r.id ORDER BY u.id DESC")
    List<User> findAllUsers();

    /**
     * 根据角色 ID 查询用户列表
     * @param roleId 角色 ID（1=普通用户，2=管理员）
     * @return 用户列表
     */
    @Select("SELECT u.*, r.role_name FROM user u LEFT JOIN role r ON u.role_id = r.id WHERE u.role_id = #{roleId} ORDER BY u.id DESC")
    List<User> findUsersByRole(@Param("roleId") Integer roleId);

    /**
     * 模糊搜索用户（支持用户名/手机号/地址，可指定角色）
     * @param keyword 搜索关键词
     * @param roleId 角色 ID（可选，null 表示不限制）
     * @return 匹配的用户列表
     */
    @Select("SELECT u.*, r.role_name FROM user u LEFT JOIN role r ON u.role_id = r.id " +
            "WHERE (u.username LIKE CONCAT('%',#{keyword},'%') OR u.phone LIKE CONCAT('%',#{keyword},'%') OR u.address LIKE CONCAT('%',#{keyword},'%')) " +
            "AND (#{roleId} IS NULL OR u.role_id = #{roleId}) ORDER BY u.id DESC")
    List<User> searchUsers(@Param("keyword") String keyword, @Param("roleId") Integer roleId);

    /**
     * 更新用户信息（支持修改角色、状态、手机号、地址）
     * @param user 包含 id 和待更新字段的用户对象
     * @return 影响的行数
     */
    @Update("UPDATE user SET phone = #{phone}, address = #{address}, role_id = #{roleId}, status = #{status} WHERE id = #{id}")
    int updateUser(User user);

}