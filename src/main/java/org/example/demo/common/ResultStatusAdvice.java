package org.example.demo.common;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 把统一响应体里的业务码同步到 HTTP 状态码。
 * <p>
 * 测评报告 SEC-10：Controller 返回 {@code Result.error(404, ...)} 时 HTTP 仍是 200，
 * 客户端与监控无法按状态码分流，只能读 body。这里做一次兜底映射：
 * 只要返回体是 {@link Result} 且其 code 是 4xx/5xx，就把 HTTP 状态改成同一个值。
 * <p>
 * 只改"当前还是 200"的响应——异常处理器已经用 {@code @ResponseStatus} 设过的状态
 * 不会被覆盖；SSE 等直接写流式响应的接口不返回 Result，也不会受影响。
 */
@RestControllerAdvice
public class ResultStatusAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType,
                            Class<? extends org.springframework.http.converter.HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body,
                                  MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends org.springframework.http.converter.HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request,
                                  ServerHttpResponse response) {
        if (!(body instanceof Result<?> result) || !(response instanceof ServletServerHttpResponse servletResponse)) {
            return body;
        }
        int code = result.getCode();
        if (code < 400 || code > 599) {
            return body;
        }
        var current = servletResponse.getServletResponse().getStatus();
        if (current != HttpStatus.OK.value()) {
            return body;
        }
        HttpStatus status = HttpStatus.resolve(code);
        if (status != null) {
            servletResponse.setStatusCode(status);
        }
        return body;
    }
}
