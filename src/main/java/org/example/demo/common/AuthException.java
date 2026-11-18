package org.example.demo.common;

/**
 * 认证类失败（用户名或密码错误、账号锁定、账号禁用）。
 * <p>
 * 单独一个类型是为了让 HTTP 状态码正确：这类失败按语义是 <b>401</b>，
 * 而不是所有 RuntimeException 一律 400。前端据此区分「该重新登录」和「参数填错了」。
 */
public class AuthException extends RuntimeException {

    public AuthException(String message) {
        super(message);
    }
}
