package com.xync.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Drone {
    private Integer id;
    private String droneCode;      // 无人机名称
    private Integer status;        // 状态：0=空闲/1=忙碌/2=故障/3=维护中

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime updateTime; // 位置更新时间

    private Integer remainingPower; // 剩余电量 (%)
    private Integer typeConfigId;  // 关联的类型配置 ID
    
    // 位置信息字段
    private Double currentLongitude;  // 当前经度
    private Double currentLatitude;   // 当前纬度
    private String currentAddress;    // 当前地址

    // 从类型配置自动获取的属性（非数据库字段，用于展示）
    private transient DroneTypeConfig typeConfig; // 类型配置对象

    // 计算剩余航程 (km)：每 1% 电量可飞行 0.5km，可根据实际需求调整系数
    public BigDecimal getRemainingDistance() {
        if (remainingPower == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(remainingPower * 0.5);
    }

    // 便捷方法：获取类型名称
    public String getTypeName() {
        if (typeConfig != null) {
            return typeConfig.getTypeName();
        }
        return null;
    }

    // 便捷方法：获取最大载重（从类型配置）
    public BigDecimal getMaxLoad() {
        if (typeConfig != null) {
            return typeConfig.getMaxLoad();
        }
        return null;
    }
}
