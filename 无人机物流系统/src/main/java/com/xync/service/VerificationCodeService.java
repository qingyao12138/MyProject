package com.xync.service;

/**
 * 验证码服务接口
 * 提供发送和验证邮箱验证码的功能
 */
public interface VerificationCodeService {
    /**
     * 生成并发送验证码到指定邮箱
     * @param email 目标邮箱
     * @return true-发送成功，false-发送失败
     */
    boolean sendVerificationCode(String email);
    
    /**
     * 验证验证码是否正确
     * @param email 邮箱
     * @param code 用户输入的验证码
     * @return true-验证通过，false-验证失败
     */
    boolean verifyCode(String email, String code);
}
