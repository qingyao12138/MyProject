package com.xync.service.impl;

import cn.hutool.core.util.RandomUtil;
import com.xync.service.VerificationCodeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.mail.*;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 验证码服务实现类
 * 使用QQ邮箱SMTP服务发送验证码
 */
@Service
public class VerificationCodeServiceImpl implements VerificationCodeService {

    private static final Logger logger = LoggerFactory.getLogger(VerificationCodeServiceImpl.class);
    
    // 存储验证码：<邮箱, 验证码信息>
    private static final ConcurrentHashMap<String, CodeInfo> CODE_STORE = new ConcurrentHashMap<>();
    
    // 验证码有效期（毫秒）- 5分钟
    private static final long CODE_EXPIRE_TIME = 5 * 60 * 1000;
    
    // 验证码长度
    private static final int CODE_LENGTH = 6;
    
    // 发送邮件的邮箱配置（从 mail.properties 配置文件读取）
    @Value("${mail.smtp.host}")
    private String smtpHost;
    
    @Value("${mail.smtp.port}")
    private String smtpPort;
    
    @Value("${mail.sender.email}")
    private String senderEmail;
    
    @Value("${mail.sender.password}")
    private String senderPassword;

    /**
     * 生成并发送验证码到指定邮箱
     */
    @Override
    public boolean sendVerificationCode(String email) {
        try {
            // 1. 生成6位随机验证码
            String code = RandomUtil.randomNumbers(CODE_LENGTH);
            
            // 2. 保存验证码（带时间戳）
            CODE_STORE.put(email, new CodeInfo(code, System.currentTimeMillis()));
            
            logger.info("为邮箱 {} 生成验证码: {}", email, code);
            
            // 3. 发送邮件
            return sendEmail(email, code);
            
        } catch (Exception e) {
            logger.error("发送验证码失败", e);
            return false;
        }
    }

    /**
     * 验证验证码是否正确
     */
    @Override
    public boolean verifyCode(String email, String code) {
        CodeInfo codeInfo = CODE_STORE.get(email);
        
        if (codeInfo == null) {
            logger.warn("邮箱 {} 未请求验证码", email);
            return false;
        }
        
        // 检查是否过期
        if (System.currentTimeMillis() - codeInfo.getCreateTime() > CODE_EXPIRE_TIME) {
            CODE_STORE.remove(email);
            logger.warn("邮箱 {} 的验证码已过期", email);
            return false;
        }
        
        // 验证验证码
        if (!codeInfo.getCode().equals(code)) {
            logger.warn("邮箱 {} 的验证码错误", email);
            return false;
        }
        
        // 验证成功后删除验证码（防止重复使用）
        CODE_STORE.remove(email);
        logger.info("邮箱 {} 验证码验证成功", email);
        return true;
    }

    /**
     * 发送邮件
     */
    private boolean sendEmail(String toEmail, String code) {
        Properties props = new Properties();
        props.setProperty("mail.smtp.host", smtpHost);
        props.setProperty("mail.smtp.port", smtpPort);
        props.setProperty("mail.smtp.auth", "true");
        props.setProperty("mail.smtp.ssl.enable", "true");
        
        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(senderEmail, senderPassword);
            }
        });
        
        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(senderEmail));
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(toEmail));
            message.setSubject("无人机配送系统 - 注册验证码");
            message.setText("您的验证码是：" + code + "\n\n验证码有效期为5分钟，请勿泄露给他人。");
            
            Transport.send(message);
            logger.info("验证码邮件发送成功: {}", toEmail);
            return true;
            
        } catch (MessagingException e) {
            logger.error("发送邮件失败", e);
            return false;
        }
    }
    
    /**
     * 内部类：验证码信息
     */
    private static class CodeInfo {
        private String code;
        private long createTime;
        
        public CodeInfo(String code, long createTime) {
            this.code = code;
            this.createTime = createTime;
        }
        
        public String getCode() {
            return code;
        }
        
        public long getCreateTime() {
            return createTime;
        }
    }
}
