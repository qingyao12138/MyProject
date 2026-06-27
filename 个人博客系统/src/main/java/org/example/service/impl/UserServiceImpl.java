/**\n * 用户服务实现类\n * 实现了用户服务接口中的所有方法，处理用户登录、注册、信息管理等业务逻辑\n * 与数据库交互，通过UserMapper进行数据操作\n */
package org.example.service.impl;

import org.example.entity.User;
import org.example.mapper.UserMapper;
import org.example.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class UserServiceImpl implements UserService {

    /**\n     * 用户数据访问对象，用于执行与用户相关的数据库操作\n     */
    private final UserMapper userMapper;

    /**\n     * 构造函数，通过依赖注入获取数据访问对象\n     * \n     * @param userMapper 用户数据访问对象\n     */
    public UserServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    /**\n     * 用户登录验证\n     * \n     * @param username 用户名\n     * @param password 密码\n     * @return 登录成功的用户对象，如果验证失败则返回null\n     */
    public User login(String username, String password) {
        return userMapper.findByUsernameAndPassword(username, password);
    }

    @Override
    /**\n     * 根据ID获取用户信息\n     * \n     * @param id 用户的唯一标识ID\n     * @return 对应ID的用户对象，如果不存在则返回null\n     */
    public User getById(Long id) {
        return userMapper.findById(id);
    }
    
    @Override
    /**\n     * 用户注册\n     * \n     * @param user 要注册的用户对象\n     * @return 注册成功返回true，如果用户名已存在则返回false\n     */
    public boolean register(User user) {
        // 检查用户名是否已存在
        if (isUsernameExists(user.getUsername())) {
            return false;
        }
        // 将新用户插入数据库
        userMapper.insert(user);
        return true;
    }
    
    @Override
    /**\n     * 检查用户名是否存在\n     * \n     * @param username 要检查的用户名\n     * @return 如果用户名已存在返回true，否则返回false\n     */
    public boolean isUsernameExists(String username) {
        // 从数据库中查询用户
        User user = userMapper.findByUsername(username);
        return user != null;
    }
    
    @Override
    @Transactional
    /**\n     * 根据ID删除用户\n     * \n     * @param userId 要删除的用户ID\n     */
    public void deleteUser(Long userId) {
        // 删除用户（在实际应用中，你可能还需要删除与用户相关的其他数据）
        userMapper.deleteById(userId);
    }
    
    @Override
    /**\n     * 获取所有用户列表\n     * \n     * @return 所有用户的列表\n     */
    public List<User> listAllUsers() {
        return userMapper.selectAll();
    }
    
    @Override
    /**\n     * 更新用户头像\n     * \n     * @param userId 用户ID\n     * @param avatarPath 新头像路径\n     */
    public void updateUserAvatar(Long userId, String avatarPath) {
        userMapper.updateAvatar(userId, avatarPath);
    }
}