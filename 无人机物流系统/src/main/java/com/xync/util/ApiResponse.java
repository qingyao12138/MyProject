package com.xync.util;

import java.util.HashMap;
import java.util.Map;

/**
 * 统一 API 响应结果封装类
 * 
 * 提供标准化的 JSON 响应格式，确保前后端交互的一致性
 * 
 * 成功响应示例：
 * {
 *   "success": true,
 *   "code": 200,
 *   "message": "操作成功",
 *   "data": { ... }
 * }
 * 
 * 失败响应示例：
 * {
 *   "success": false,
 *   "code": 400,
 *   "message": "参数错误",
 *   "data": null
 * }
 */
public class ApiResponse {
    
    private boolean success;
    private int code;
    private String message;
    private Object data;
    
    // ========== 构造函数 ==========
    
    private ApiResponse(boolean success, int code, String message, Object data) {
        this.success = success;
        this.code = code;
        this.message = message;
        this.data = data;
    }
    
    // ========== 成功响应工厂方法 ==========
    
    /**
     * 创建成功响应（无数据）
     */
    public static ApiResponse success() {
        return new ApiResponse(true, 200, "操作成功", null);
    }
    
    /**
     * 创建成功响应（带消息）
     */
    public static ApiResponse success(String message) {
        return new ApiResponse(true, 200, message, null);
    }
    
    /**
     * 创建成功响应（带数据）
     */
    public static ApiResponse success(Object data) {
        return new ApiResponse(true, 200, "操作成功", data);
    }
    
    /**
     * 创建成功响应（带消息和数据）
     */
    public static ApiResponse success(String message, Object data) {
        return new ApiResponse(true, 200, message, data);
    }
    
    // ========== 失败响应工厂方法 ==========
    
    /**
     * 创建失败响应（默认 400 错误）
     */
    public static ApiResponse error(String message) {
        return new ApiResponse(false, 400, message, null);
    }
    
    /**
     * 创建失败响应（指定错误码）
     */
    public static ApiResponse error(int code, String message) {
        return new ApiResponse(false, code, message, null);
    }
    
    /**
     * 创建失败响应（带数据，用于返回详细错误信息）
     */
    public static ApiResponse error(int code, String message, Object data) {
        return new ApiResponse(false, code, message, data);
    }
    
    // ========== 转换为 Map（兼容旧代码） ==========
    
    /**
     * 将响应对象转换为 Map，便于与现有代码兼容
     */
    public Map<String, Object> toMap() {
        Map<String, Object> result = new HashMap<>();
        result.put("success", this.success);
        result.put("code", this.code);
        result.put("message", this.message);
        if (this.data != null) {
            result.put("data", this.data);
        }
        return result;
    }
    
    // ========== Getter 方法 ==========
    
    public boolean isSuccess() {
        return success;
    }
    
    public int getCode() {
        return code;
    }
    
    public String getMessage() {
        return message;
    }
    
    public Object getData() {
        return data;
    }
}
