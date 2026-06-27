package com.xync.exception;

/**
 * 自定义业务异常类
 * 
 * 用于在 Service 层抛出业务相关的异常，由全局异常处理器统一捕获
 * 
 * 使用示例：
 * throw new BusinessException("用户名已存在");
 * throw new BusinessException(403, "无权限访问");
 */
public class BusinessException extends RuntimeException {
    
    private int code;
    
    /**
     * 创建业务异常（默认 400 错误码）
     * @param message 异常消息
     */
    public BusinessException(String message) {
        super(message);
        this.code = 400;
    }
    
    /**
     * 创建业务异常（指定错误码）
     * @param code 错误码
     * @param message 异常消息
     */
    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
    
    /**
     * 创建业务异常（带原始异常）
     * @param message 异常消息
     * @param cause 原始异常
     */
    public BusinessException(String message, Throwable cause) {
        super(message, cause);
        this.code = 400;
    }
    
    /**
     * 创建业务异常（指定错误码和原始异常）
     * @param code 错误码
     * @param message 异常消息
     * @param cause 原始异常
     */
    public BusinessException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
    
    public int getCode() {
        return code;
    }
}
