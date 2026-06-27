package com.xync.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 高德地图安全密钥配置
 * 
 * 使用说明：
 * 1. 登录高德开放平台控制台 (https://console.amap.com/dev/index)
 * 2. 找到你的 Key，点击"设置"获取安全密钥 (Security Code)
 * 3. 将安全密钥填写到下方的 secretKey 变量中
 * 
 * 注意：JS API 的安全密钥已在前端 JSP 页面中设置
 * 此配置仅用于日志记录和调试
 */
@Configuration
public class AMapSecurityConfig {
    
    /**
     * 配置高德地图安全密钥
     * 
     * 重要：此方法会在 Spring 容器初始化时自动执行
     * JS API 的安全密钥在各个 JSP 页面中直接设置
     */
    @Bean
    public void initAMapSecurity() {
        String secretKey = ""/* 配置你的安全密钥 */;
        
        System.out.println("===========================================");
        System.out.println("=== 高德地图安全密钥配置 ===");
        System.out.println("API Key:配置你的apikey");
        System.out.println("安全密钥：" + (secretKey != null && !secretKey.isEmpty() ? "✅ 已配置" : "❌ 未配置"));
        System.out.println("说明：JS API 安全密钥已在各 JSP 页面中设置");
        System.out.println("===========================================");
    }
}
