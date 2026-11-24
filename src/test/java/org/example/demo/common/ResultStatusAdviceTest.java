package org.example.demo.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 业务码 → HTTP 状态码映射的回归测试（对应测评 SEC-10）。
 */
class ResultStatusAdviceTest {

    private final ResultStatusAdvice advice = new ResultStatusAdvice();

    private int write(Result<?> body) {
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        advice.beforeBodyWrite(body, null, MediaType.APPLICATION_JSON, null, null, response);
        return servletResponse.getStatus();
    }

    @Test
    @DisplayName("业务码 404 映射为 HTTP 404")
    void notFound() {
        assertEquals(404, write(Result.error(404, "不存在")));
    }

    @Test
    @DisplayName("业务码 400/403 映射为对应状态")
    void clientErrors() {
        assertEquals(400, write(Result.error(400, "参数不对")));
        assertEquals(403, write(Result.error(403, "没有权限")));
    }

    @Test
    @DisplayName("成功响应保持 200")
    void successStays200() {
        assertEquals(200, write(Result.success()));
    }

    @Test
    @DisplayName("非 Result 返回体不处理")
    void nonResultIgnored() {
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        advice.beforeBodyWrite("plain", null, MediaType.TEXT_PLAIN, null, null, response);
        assertEquals(200, servletResponse.getStatus());
    }
}
