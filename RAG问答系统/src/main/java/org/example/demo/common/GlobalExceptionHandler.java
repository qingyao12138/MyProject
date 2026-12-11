package org.example.demo.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 认证失败：401。放在 RuntimeException 之前，Spring 会优先匹配更具体的类型。
     */
    @ExceptionHandler(AuthException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<Void> handleAuthException(AuthException e) {
        log.warn("认证失败：{}", e.getMessage());
        return Result.error(401, e.getMessage());
    }

    @ExceptionHandler(RuntimeException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleRuntimeException(RuntimeException e) {
        log.error("业务异常：{}", e.getMessage(), e);
        return Result.error(400, safeMessage(e));
    }

    /**
     * 业务异常回显原文（"用户名已存在"这类是给人看的），技术异常统一话术。
     * <p>
     * 原来无差别回显 {@code e.getMessage()}：一条 SQL 语法错误会把 SQL 片段、
     * 表名、列名一起返回给前端；空指针会带上变量名。这些都属于内部结构泄露。
     */
    private String safeMessage(Throwable e) {
        if (e instanceof NullPointerException
                || e instanceof IllegalStateException
                || e instanceof org.springframework.dao.DataAccessException) {
            return "请求处理失败，请稍后重试";
        }
        String message = e.getMessage();
        if (message == null || message.isBlank()) {
            return "请求处理失败，请稍后重试";
        }
        // 过长的 message 多半是框架拼的详细信息，不整段回显
        return message.length() > 200 ? "请求处理失败，请稍后重试" : message;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleValidationException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(", "));
        return Result.error(400, message);
    }

    @ExceptionHandler(BadCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<Void> handleBadCredentialsException(BadCredentialsException e) {
        return Result.error(401, "用户名或密码错误");
    }

    /**
     * 内容协商失败：客户端的 Accept 头与接口 produces 不匹配。
     * 典型场景是流式问答（produces = text/event-stream）被以 Accept: application/json 调用，
     * 若不单独处理会落进通用异常分支返回 500，对调用方是误导。
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    @ResponseStatus(HttpStatus.NOT_ACCEPTABLE)
    public Result<Void> handleNotAcceptable(HttpMediaTypeNotAcceptableException e) {
        log.warn("内容协商失败：{}", e.getMessage());
        return Result.error(406, "接口不返回该 Accept 类型；流式问答请携带 Accept: text/event-stream");
    }

    /**
     * 路径不存在。
     *
     * <p>不单独处理的话会落进下面的 {@code Exception} 分支变成 500 + 一整段堆栈：
     * 对方只是把接口名打错了，却收到"服务器内部错误"，还会把 `No static resource api/xxx`
     * 这种内部结构写在响应里。爬虫扫目录时更会刷满错误日志。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Result<Void> handleNoResourceFound(NoResourceFoundException e) {
        log.debug("路径不存在：{}", e.getResourcePath());
        return Result.error(404, "接口不存在");
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Result<Void> handleAccessDeniedException(AccessDeniedException e) {
        return Result.error(403, "没有权限访问");
    }

    /**
     * 上传超限：413，而不是落到通用异常分支变成 500。
     * Spring 的 multipart 上限与 nginx 的 client_max_body_size 都是 30MB，
     * 正常情况 nginx 先拦；直连后端时由这里兜底。
     */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    public Result<Void> handleMaxUploadSize(
            org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        log.warn("上传文件超过大小限制：{}", e.getMessage());
        return Result.error(413, "文件超过 30MB 上限，请压缩后重试");
    }

    /**
     * 方法不允许：405。原来落进通用分支变 500，监控与调用方都无法区分"写错方法"和"服务故障"。
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.debug("请求方法不支持：{}", e.getMessage());
        return Result.error(405, "请求方法不支持");
    }

    /**
     * 缺少必填请求参数：400。只回显参数名，不回显异常栈或类名。
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleMissingParameter(MissingServletRequestParameterException e) {
        return Result.error(400, "缺少必填参数：" + e.getParameterName());
    }

    /**
     * 参数类型错误：400。原来会把 "Failed to convert java.lang.String to java.lang.Integer"
     * 整段回传，等于告诉攻击者参数类型与框架版本（测评 SEC-10）。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return Result.error(400, "参数格式不正确：" + e.getName());
    }

    /**
     * 请求体无法解析（malformed JSON / 类型不匹配）：400，返回中文固定话术，
     * 不回传 Jackson 的英文异常细节。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleUnreadableBody(HttpMessageNotReadableException e) {
        log.debug("请求体解析失败：{}", e.getMessage());
        return Result.error(400, "请求体格式不正确");
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常：{}", e.getMessage(), e);
        return Result.error(500, "系统内部错误");
    }
}