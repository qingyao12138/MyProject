/**\n * 用户服务接口\n * 定义了用户相关的业务操作方法，包括用户登录、注册、信息管理等功能\n */
package org.example.service;

import org.example.entity.User;
import java.util.List;

public interface UserService {

    /**\n     * 用户登录验证\n     * \n     * @param username 用户名\n     * @param password 密码\n     * @return 登录成功的用户对象，如果验证失败则返回null\n     */
    User login(String username, String password);

    /**\n     * 根据ID获取用户信息\n     * \n     * @param id 用户的唯一标识ID\n     * @return 对应ID的用户对象，如果不存在则返回null\n     */
    User getById(Long id);
    
    // 添加注册相关方法
    /**\n     * 用户注册\n     * \n     * @param user 要注册的用户对象\n     * @return 注册成功返回true，如果用户名已存在则返回false\n     */
    boolean register(User user);
    
    /**\n     * 检查用户名是否存在\n     * \n     * @param username 要检查的用户名\n     * @return 如果用户名已存在返回true，否则返回false\n     */
    boolean isUsernameExists(String username);
    
    // 添加删除用户方法
    /**\n     * 根据ID删除用户\n     * \n     * @param userId 要删除的用户ID\n     */
    void deleteUser(Long userId);
    
    // 获取所有用户列表
    /**\n     * 获取所有用户列表\n     * \n     * @return 所有用户的列表\n     */
    List<User> listAllUsers();
    
    // 更新用户头像
    /**\n     * 更新用户头像\n     * \n     * @param userId 用户ID\n     * @param avatarPath 新头像路径\n     */
    void updateUserAvatar(Long userId, String avatarPath);
}