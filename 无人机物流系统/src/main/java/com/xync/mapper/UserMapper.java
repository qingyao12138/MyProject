package com.xync.mapper;

import com.xync.pojo.User;
import org.apache.ibatis.annotations.*;

/**
 * 用户数据访问接口（User 表）
 * 
 * 提供用户登录、注册、信息查询和更新等数据库操作
 */
@Mapper
public interface UserMapper {
    
    /**
     * 根据用户名查询用户信息（含角色名称）
     * @param username 用户名
     * @return 用户对象（包含 role_name 字段）
     */
    @Select("SELECT u.*, r.role_name " +
            "FROM user u " +
            "LEFT JOIN role r ON u.role_id = r.id " +
            "WHERE u.username = #{username}")
    User findByUsername(@Param("username") String username);

    /**
     * 检查用户名是否已存在
     * @param username 待检查的用户名
     * @return 存在的记录数（0=不存在，>0=已存在）
     */
    @Select("SELECT COUNT(*) FROM user WHERE username = #{username}")
    int checkUsername(@Param("username") String username);

    /**
     * 添加新用户（默认 role_id=1 普通用户，status=1 启用）
     * @param user 用户对象
     * @return 影响的行数
     */
    @Insert("INSERT INTO user(username, password, phone, email, address, role_id, status) VALUES(#{username}, #{password}, #{phone}, #{email}, #{address}, 1, 1)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int addUser(User user);

    /**
     * 根据 ID 查询用户详情
     * @param id 用户 ID
     * @return 用户对象
     */
    @Select("SELECT * FROM user WHERE id = #{id}")
    User findById(@Param("id") Integer id);

    /**
     * 更新用户基本信息（仅手机号）
     * @param user 包含 id 和 phone 的用户对象
     * @return 影响的行数
     */
    @Update("UPDATE user SET phone = #{phone} WHERE id = #{id}")
    int updateUserInfo(User user);

    /**
     * 检查手机号是否已被注册
     * @param phone 手机号
     * @return 存在的记录数
     */
    @Select("SELECT COUNT(*) FROM user WHERE phone = #{phone}")
    int checkPhoneExists(@Param("phone") String phone);

    /**
     * 根据手机号查询用户
     * @param phone 手机号
     * @return 用户对象
     */
    @Select("SELECT * FROM user WHERE phone = #{phone}")
    User selectByPhone(@Param("phone") String phone);

    /**
     * 根据邮箱查询用户
     * @param email 邮箱
     * @return 用户对象
     */
    @Select("SELECT * FROM user WHERE email = #{email}")
    User selectByEmail(@Param("email") String email);

    /**
     * 更新用户完整信息（手机号 + 密码）
     * @param user 包含 id、phone、password 的用户对象
     * @return 影响的行数
     */
    @Update("UPDATE user SET phone = #{phone}, password = #{password} WHERE id = #{id}")
    int updateById(User user);
}