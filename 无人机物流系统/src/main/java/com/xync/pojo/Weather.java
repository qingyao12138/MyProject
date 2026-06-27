package com.xync.pojo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class Weather {
    private Integer id;
    private String area;           // 区域
    private String weather;        // 天气状况（晴/雨/雪/风）
    private Integer windLevel;     // 风力等级
    private String tips;           // 配送提示
    private LocalDateTime updateTime; // 更新时间
    
    // 新增字段：从高德 API 获取的扩展信息
    private String temperature;    // 温度（摄氏度）
    private String humidity;       // 湿度（百分比）
    private String windDirection;  // 风向
    private String obstacleTips;   // 避障建议（根据天气自动生成）
}