package com.xync.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 高德地图配置类 - 向所有 JSP 页面注入地图 API 配置
 */
@Configuration
public class AMapConfigInjector implements WebMvcConfigurer {

    @Value("${amap.security.code}")
    private String securityCode;

    @Value("${amap.api.key}")
    private String apiKey;

    @Value("${amap.api.version}")
    private String apiVersion;

}
