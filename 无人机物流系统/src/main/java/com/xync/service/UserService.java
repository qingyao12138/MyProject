package com.xync.service;

import com.xync.pojo.User;

public interface UserService {
    // 登录验证（明文密码）
    User login(String username, String password);
    // 检查用户名是否存在
    boolean checkUsername(String username);
    // 注册用户
    boolean register(User user);
    // 根据ID查询用户
    User findById(Integer id);
    // 更新用户信息（仅手机号）
    boolean updateUserInfo(User user);
    // 校验手机号是否已存在
    boolean checkPhoneExists(String phone);
    // 根据手机号查询用户
    User getUserByPhone(String phone);
    // 根据邮箱查询用户
    User getUserByEmail(String email);
    // 更新用户信息（支持手机号+密码）
    boolean updateUser(User user);
}