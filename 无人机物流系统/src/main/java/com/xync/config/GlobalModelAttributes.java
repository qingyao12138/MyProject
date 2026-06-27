package com.xync.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import javax.servlet.http.HttpServletRequest;

/**
 * 全局模型属性注入器
 * 将高德地图配置注入到所有 JSP 页面的 Model 中
 */
@ControllerAdvice
public class GlobalModelAttributes {

    @Value("${amap.security.code}")
    private String amapSecurityCode;

    @Value("${amap.api.key}")
    private String amapApiKey;

    @Value("${amap.api.version}")
    private String amapApiVersion;

    @Value("${amap.weather.key}")
    private String amapWeatherKey;

    /**
     * 为所有请求添加高德地图配置到 Model
     */
    @ModelAttribute
    public void addAmapAttributes(HttpServletRequest request) {
        // 使用下划线代替点号，避免 JSP EL 表达式解析歧义
        request.setAttribute("amap_security_code", amapSecurityCode);
        request.setAttribute("amap_api_key", amapApiKey);
        request.setAttribute("amap_api_version", amapApiVersion);
        request.setAttribute("amap_weather_key", amapWeatherKey);
    }
}
