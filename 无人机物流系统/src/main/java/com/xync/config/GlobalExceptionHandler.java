package com.xync.config;

import com.xync.exception.BusinessException;
import com.xync.util.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常处理器
 * 
 * 统一捕获和处理所有 Controller 层抛出的异常，确保：
 * 1. AJAX 请求返回统一的 JSON 格式
 * 2. 页面请求返回友好的错误页面
 * 3. 记录详细的异常日志便于排查问题
 */
@ControllerAdvice
public class GlobalExceptionHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    
    /**
     * 处理业务异常（BusinessException）
     * 
     * 用于处理 Service 层抛出的业务逻辑异常
     * 例如：用户名已存在、权限不足、数据不存在等
     */
    @ExceptionHandler(BusinessException.class)
    @ResponseBody
    public ApiResponse handleBusinessException(BusinessException e, HttpServletRequest request) {
        logger.warn("业务异常: {} - {}", e.getCode(), e.getMessage());
        
        // 判断是否为 AJAX 请求
        if (isAjaxRequest(request)) {
            return ApiResponse.error(e.getCode(), e.getMessage());
        }
        
        // 页面请求：将异常信息添加到 Model，返回错误页面
        // 注意：这里需要根据实际情况调整，目前先返回 JSON
        return ApiResponse.error(e.getCode(), e.getMessage());
    }
    
    /**
     * 处理参数缺失异常
     * 
     * 当前端缺少必需参数时触发
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseBody
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse handleMissingParams(MissingServletRequestParameterException e) {
        String paramName = e.getParameterName();
        logger.warn("缺少必需参数: {}", paramName);
        return ApiResponse.error(400, "缺少必需参数: " + paramName);
    }
    
    /**
     * 处理文件上传大小超限异常
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseBody
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public ApiResponse handleMaxUploadSizeExceeded(MaxUploadSizeExceededException e) {
        logger.warn("文件上传大小超限");
        return ApiResponse.error(413, "上传文件大小超出限制，请压缩后重试");
    }
    
    /**
     * 处理 404 异常（资源未找到）
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    @ResponseBody
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse handleNotFound(NoHandlerFoundException e) {
        logger.warn("资源未找到: {}", e.getRequestURL());
        return ApiResponse.error(404, "请求的资源不存在");
    }
    
    /**
     * 处理所有未捕获的异常（兜底处理）
     * 
     * 用于捕获系统级异常，如 NullPointerException、SQLException 等
     */
    @ExceptionHandler(Exception.class)
    @ResponseBody
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse handleException(Exception e, HttpServletRequest request) {
        logger.error("系统异常: ", e);
        
        // 生产环境应隐藏详细错误信息，避免泄露敏感数据
        String message = "系统内部错误，请联系管理员";
        
        // 开发环境可以返回详细错误信息（可选）
        // String message = e.getMessage();
        
        return ApiResponse.error(500, message);
    }
    
    /**
     * 判断是否为 AJAX 请求
     */
    private boolean isAjaxRequest(HttpServletRequest request) {
        String requestedWith = request.getHeader("X-Requested-With");
        return "XMLHttpRequest".equals(requestedWith);
    }
}
