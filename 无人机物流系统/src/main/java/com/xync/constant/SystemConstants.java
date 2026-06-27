package com.xync.constant;

/**
 * 系统常量定义类
 * 
 * 统一管理所有业务状态码、角色ID等常量，避免硬编码
 */
public class SystemConstants {
    
    // ========== 用户角色常量 ==========
    
    /** 普通用户角色 ID */
    public static final Integer ROLE_USER = 1;
    
    /** 管理员角色 ID */
    public static final Integer ROLE_ADMIN = 2;
    
    // ========== 用户状态常量 ==========
    
    /** 用户状态：禁用 */
    public static final Integer USER_STATUS_DISABLED = 0;
    
    /** 用户状态：启用 */
    public static final Integer USER_STATUS_ENABLED = 1;
    
    // ========== 运单状态常量 ==========
    
    /** 运单状态：待审核 */
    public static final Integer WAYBILL_STATUS_PENDING = 0;
    
    /** 运单状态：运送中（审核通过后直接设为此状态） */
    public static final Integer WAYBILL_STATUS_DELIVERING = 1;
    
    /** 运单状态：已送达 */
    public static final Integer WAYBILL_STATUS_DELIVERED = 3;
    
    /** 运单状态：已取消 */
    public static final Integer WAYBILL_STATUS_CANCELLED = 4;
    
    /** 运单状态：审核拒绝 */
    public static final Integer WAYBILL_STATUS_REJECTED = 5;
    
    // ========== 无人机状态常量 ==========
    
    /** 无人机状态：空闲 */
    public static final Integer DRONE_STATUS_IDLE = 0;
    
    /** 无人机状态：忙碌（执行任务中） */
    public static final Integer DRONE_STATUS_BUSY = 1;
    
    /** 无人机状态：故障 */
    public static final Integer DRONE_STATUS_FAULT = 2;
    
    /** 无人机状态：维护中 */
    public static final Integer DRONE_STATUS_MAINTENANCE = 3;
    
    // ========== 语音指令执行状态 ==========
    
    /** 指令状态：待执行 */
    public static final String COMMAND_STATUS_PENDING = "0";
    
    /** 指令状态：执行中 */
    public static final String COMMAND_STATUS_EXECUTING = "1";
    
    /** 指令状态：已完成 */
    public static final String COMMAND_STATUS_COMPLETED = "2";
    
    /** 指令状态：执行失败 */
    public static final String COMMAND_STATUS_FAILED = "3";
    
    // ========== 审核结果常量 ==========
    
    /** 审核结果：通过 */
    public static final Integer AUDIT_RESULT_APPROVE = 1;
    
    /** 审核结果：拒绝 */
    public static final Integer AUDIT_RESULT_REJECT = 0;
    
    // ========== 紧急程度常量 ==========
    
    /** 非紧急订单 */
    public static final Integer NOT_URGENT = 0;
    
    /** 紧急订单 */
    public static final Integer IS_URGENT = 1;
    
    // ========== 私有构造函数，防止实例化 ==========
    
    private SystemConstants() {
        throw new UnsupportedOperationException("常量类不允许实例化");
    }
}
