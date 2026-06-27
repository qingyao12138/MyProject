package com.xync.util;

import com.xync.pojo.Weather;

/**
 * 天气业务工具类
 * 
 * 提供通用的天气相关判断和格式化方法，避免代码重复
 */
public class WeatherUtils {
    
    /**
     * 判断当前天气是否适合无人机配送
     * 
     * 不可配送条件：
     * 1. 风力 >= 6 级
     * 2. 天气包含"雨"、"雪"、"雾"等恶劣天气
     * 
     * @param weather 天气对象
     * @return true-可配送，false-不可配送
     */
    public static boolean canDeliver(Weather weather) {
        if (weather == null) {
            return false;
        }
        
        // 风力检查
        if (weather.getWindLevel() >= 6) {
            return false;
        }
        
        // 恶劣天气检查
        String weatherCondition = weather.getWeather();
        if (weatherCondition == null || weatherCondition.isEmpty()) {
            return false;
        }
        
        return !weatherCondition.contains("雨") && 
               !weatherCondition.contains("雪") && 
               !weatherCondition.contains("雾");
    }
    
    /**
     * 获取天气状态描述
     * 
     * @param weather 天气对象
     * @return 状态描述字符串
     */
    public static String getWeatherStatusDescription(Weather weather) {
        if (weather == null) {
            return "无天气数据";
        }
        
        StringBuilder desc = new StringBuilder();
        desc.append(weather.getArea()).append(" - ");
        desc.append(weather.getWeather()).append(", ");
        desc.append("温度:").append(weather.getTemperature()).append("℃, ");
        desc.append("风力:").append(weather.getWindLevel()).append("级");
        
        if (canDeliver(weather)) {
            desc.append(" [✓ 可配送]");
        } else {
            desc.append(" [✗ 不可配送]");
        }
        
        return desc.toString();
    }
}
