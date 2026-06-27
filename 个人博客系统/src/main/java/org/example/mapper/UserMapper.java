/**\n * 用户数据访问接口\n * 定义了与用户表相关的数据库操作方法，包括用户登录、注册、信息管理等功能\n * 使用MyBatis注解方式实现SQL映射\n */
package org.example.mapper;

import org.example.entity.User;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface UserMapper {

    /**\n     * 根据用户名和密码查询用户\n     * 用于用户登录验证，限制返回一条记录\n     * \n     * @param username 用户名\n     * @param password 密码\n     * @return 匹配用户名和密码的用户对象，如果不存在则返回null\n     */
    @Select("SELECT id, username, password, email, avatar, create_time FROM user WHERE username = #{username} AND password = #{password} LIMIT 1")
    User findByUsernameAndPassword(@Param("username") String username,
                                   @Param("password") String password);

    /**\n     * 根据ID查询用户\n     * \n     * @param id 用户的唯一标识ID\n     * @return 对应ID的用户对象，如果不存在则返回null\n     */
    @Select("SELECT id, username, password, email, avatar, create_time FROM user WHERE id = #{id}")
    User findById(@Param("id") Long id);
    
    // 添加注册相关方法
    /**\n     * 插入新用户\n     * 将用户对象插入到用户表中，并自动生成主键ID\n     * \n     * @param user 要插入的用户对象\n     */
    @Insert("INSERT INTO user(username, password, email, avatar, create_time) VALUES(#{username}, #{password}, #{email}, #{avatar}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(User user);
    
    /**\n     * 根据用户名查询用户\n     * 用于检查用户名是否已存在\n     * \n     * @param username 用户名\n     * @return 对应用户名的用户对象，如果不存在则返回null\n     */
    @Select("SELECT id, username, password, email, avatar, create_time FROM user WHERE username = #{username}")
    User findByUsername(@Param("username") String username);
    
    // 添加删除用户方法
    /**\n     * 根据ID删除用户\n     * \n     * @param id 要删除的用户ID\n     */
    @Delete("DELETE FROM user WHERE id = #{id}")
    void deleteById(@Param("id") Long id);
    
    // 获取所有用户
    /**\n     * 查询所有用户\n     * 按创建时间倒序排列\n     * \n     * @return 所有用户的列表\n     */
    @Select("SELECT id, username, password, email, avatar, create_time FROM user ORDER BY create_time DESC")
    List<User> selectAll();
    
    /**\n     * 更新用户头像\n     * \n     * @param userId 用户ID\n     * @param avatarPath 新头像路径\n     */
    @Update("UPDATE user SET avatar = #{avatarPath} WHERE id = #{userId}")
    void updateAvatar(@Param("userId") Long userId, @Param("avatarPath") String avatarPath);
}