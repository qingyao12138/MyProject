package com.xync.pojo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Waybill {
    private Integer id;
    private String waybillCode;      // 运单编号
    private Integer userId;          // 所属用户 ID
    private String username;         // 关联的用户名
    private Integer droneId;         // 分配的无人机 ID（可为空）
    private String droneCode;
    private String goodsName;        // 货物名称
    private BigDecimal goodsWeight;  // 货物重量 (kg)
    private String startAddress;    // 出发地址
    private String endAddress;      // 目的地址
    private Integer status;          // 运单状态：0=待审核/1=运送中/3=已送达/4=已取消/5=审核拒绝
    private LocalDateTime createTime;
    private LocalDateTime auditTime;
    private LocalDateTime finishTime;
    private BigDecimal estimatedPrice; // 预估价格

    // 新增字段：用户选择的无人机类型
    private String preferredDroneType; // 用户偏好的无人机类型
    private String remark; // 备注信息
    // 新增字段：配送方式 (0=普通，1=加急)
    private Integer isUrgent;

}