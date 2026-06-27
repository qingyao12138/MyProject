package com.xync.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 无人机历史轨迹实体类
 */
@Data
public class DroneLocationTrace {
    private Integer id;
    private Integer droneId;
    private Double longitude;      // 经度
    private Double latitude;       // 纬度
    private String address;        // 地址描述
    private Double altitude;       // 海拔高度(米)
    private Double speed;          // 速度(km/h)
    private Integer batteryLevel;  // 电池电量(%)
    private Integer status;        // 状态: 1-正常飞行, 2-悬停, 3-降落
    
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;  // 记录时间
}
