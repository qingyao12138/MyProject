package com.xync.util;

import java.util.regex.Pattern;

/**
 * 表单验证工具类
 * 
 * 提供通用的输入验证方法，避免在各处重复编写验证逻辑
 */
public class ValidationUtils {
    
    // 手机号正则：1开头，第二位3-9，后面9位数字
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    
    // 邮箱正则：基础格式验证
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$");
    
    // 用户名正则：不允许包含汉字
    private static final Pattern CHINESE_PATTERN = Pattern.compile("[\u4e00-\u9fa5]");
    
    /**
     * 验证手机号格式
     * @param phone 手机号
     * @return true-格式正确，false-格式错误
     */
    public static boolean isValidPhone(String phone) {
        if (phone == null || phone.isEmpty()) {
            return false;
        }
        return PHONE_PATTERN.matcher(phone).matches();
    }
    
    /**
     * 验证邮箱格式
     * @param email 邮箱地址
     * @return true-格式正确，false-格式错误
     */
    public static boolean isValidEmail(String email) {
        if (email == null || email.isEmpty()) {
            return false;
        }
        return EMAIL_PATTERN.matcher(email).matches();
    }
    
    /**
     * 验证密码强度（至少6位）
     * @param password 密码
     * @return true-符合要求，false-不符合要求
     */
    public static boolean isValidPassword(String password) {
        return password != null && password.length() >= 6;
    }
    
    /**
     * 检查字符串是否包含汉字
     * @param text 待检查文本
     * @return true-包含汉字，false-不包含汉字
     */
    public static boolean containsChinese(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        return CHINESE_PATTERN.matcher(text).find();
    }
    
    /**
     * 验证用户名（不能包含汉字）
     * @param username 用户名
     * @return true-合法，false-不合法
     */
    public static boolean isValidUsername(String username) {
        if (username == null || username.isEmpty()) {
            return false;
        }
        return !containsChinese(username);
    }
    
    /**
     * 验证两次密码是否一致
     * @param password 密码
     * @param confirmPassword 确认密码
     * @return true-一致，false-不一致
     */
    public static boolean isPasswordMatch(String password, String confirmPassword) {
        if (password == null || confirmPassword == null) {
            return false;
        }
        return password.equals(confirmPassword);
    }
}
