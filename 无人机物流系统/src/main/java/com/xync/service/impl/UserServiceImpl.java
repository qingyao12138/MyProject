package com.xync.service.impl;

import com.xync.mapper.UserMapper;
import com.xync.pojo.User;
import com.xync.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 用户服务实现类
 * 提供用户登录、注册、信息查询和更新等业务逻辑
 * 使用 SHA-256 哈希算法对密码进行加密存储
 */
@Service
@Transactional
public class UserServiceImpl implements UserService {

    @Autowired
    private UserMapper userMapper;

    /**
     * 使用 SHA-256 算法对密码进行哈希加密
     * @param password 明文密码
     * @return 加密后的哈希值（64位十六进制字符串）
     */
    private String encryptPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes("UTF-8"));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            throw new RuntimeException("密码加密失败", e);
        }
    }

    /**
     * 用户登录验证
     * @param username 用户名
     * @param password 密码（明文，会自动加密后对比）
     * @return 登录成功返回用户对象，失败返回 null
     */
    @Override
    public User login(String username, String password) {
        // 1. 根据用户名查询用户
        User user = userMapper.findByUsername(username);
        if (user == null) {
            return null;
        }
        
        // 2. 验证密码（将输入密码加密后与数据库中的哈希值对比）
        String encryptedPassword = encryptPassword(password);
        if (!encryptedPassword.equals(user.getPassword())) {
            return null;
        }
        
        // 3. 检查账号状态（必须为启用状态）
        if (user.getStatus() != 1) {
            return null;
        }
        
        return user;
    }

    /**
     * 检查用户名是否已存在
     * @param username 待检查的用户名
     * @return true-已存在，false-不存在
     */
    @Override
    public boolean checkUsername(String username) {
        return userMapper.checkUsername(username) > 0;
    }

    /**
     * 用户注册
     * @param user 用户信息对象（密码会被自动加密）
     * @return true-注册成功，false-注册失败（用户名已存在）
     */
    @Override
    public boolean register(User user) {
        // 1. 检查用户名是否已被占用
        if (checkUsername(user.getUsername())) {
            return false;
        }
        
        // 2. 对密码进行 SHA-256 加密
        String encryptedPassword = encryptPassword(user.getPassword());
        user.setPassword(encryptedPassword);
        
        // 3. 插入新用户（默认 role_id=1 普通用户，status=1 启用）
        return userMapper.addUser(user) > 0;
    }

    /**
     * 根据 ID 查询用户详情
     * @param id 用户 ID
     * @return 用户对象
     */
    @Override
    public User findById(Integer id) {
        return userMapper.findById(id);
    }

    /**
     * 更新用户基本信息（手机号等）
     * @param user 包含更新信息的用户对象
     * @return true-更新成功，false-更新失败
     */
    @Override
    public boolean updateUserInfo(User user) {
        // 仅更新手机号等非敏感字段
        return userMapper.updateUserInfo(user) > 0;
    }

    /**
     * 检查手机号是否已被注册
     * @param phone 手机号
     * @return true-已存在，false-不存在
     */
    @Override
    public boolean checkPhoneExists(String phone) {
        return userMapper.checkPhoneExists(phone) > 0;
    }

    /**
     * 根据手机号查询用户
     * @param phone 手机号
     * @return 用户对象
     */
    @Override
    public User getUserByPhone(String phone) {
        return userMapper.selectByPhone(phone);
    }

    /**
     * 根据邮箱查询用户
     * @param email 邮箱
     * @return 用户对象
     */
    @Override
    public User getUserByEmail(String email) {
        return userMapper.selectByEmail(email);
    }

    /**
     * 更新用户完整信息（包括密码）
     * @param user 包含更新信息的用户对象
     * @return true-更新成功，false-更新失败
     */
    @Override
    public boolean updateUser(User user) {
        // 如果提供了新密码，则进行加密
        if (user.getPassword() != null && !user.getPassword().isEmpty()) {
            String encryptedPassword = encryptPassword(user.getPassword());
            user.setPassword(encryptedPassword);
        }
        // 调用支持手机号+密码更新的方法
        return userMapper.updateById(user) > 0;
    }
}