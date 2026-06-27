package com.xync.pojo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class DroneTypeConfig {
    private Integer id;
    private String typeName;        // 无人机类型名称
    private BigDecimal minLoad;     // 最小载重 (kg)
    private BigDecimal maxLoad;     // 最大载重 (kg)
    private BigDecimal maxDistance; // 最大飞行距离 (km)
    private Integer minDuration;    // 最小续航 (分钟)
    private Integer maxDuration;    // 最大续航 (分钟)
    private Integer minSpeed;       // 最小速度 (km/h)
    private Integer maxSpeed;       // 最大速度 (km/h)
    private String obstacleLevel;   // 避障等级描述
    private String description;     // 类型描述
    private String icon;            // 图标
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    // ===== 新增计费相关字段 =====
    private BigDecimal baseFee;     // 起步费/基础费
    private BigDecimal distanceUnitPrice; // 里程单价（元/km）
    private BigDecimal weightUnitPrice;   // 重量单价（元/kg）
    private BigDecimal emergencyRate;     // 应急超重载加价比例（如1.3）
}
