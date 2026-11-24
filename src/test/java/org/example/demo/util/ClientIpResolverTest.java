package org.example.demo.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 客户端 IP 解析的回归测试（对应测评 SEC-05）。
 * <p>
 * 关键断言：**只有受信代理**写入的转发头才被采信。直接访问 8080 的请求即使带了
 * X-Real-IP 也不能改变限流 key，否则轮换这个头就能无限重试登录。
 */
class ClientIpResolverTest {

    private MockHttpServletRequest request(String remoteAddr, String realIp) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        if (realIp != null) {
            request.addHeader("X-Real-IP", realIp);
        }
        return request;
    }

    @Test
    @DisplayName("受信代理转发时采用 X-Real-IP")
    void trustedProxyUsesHeader() {
        ClientIpResolver resolver = new ClientIpResolver("172.16.0.0/12", "");
        assertEquals("1.2.3.4", resolver.resolve(request("172.18.0.5", "1.2.3.4")));
    }

    @Test
    @DisplayName("不受信来源伪造 X-Real-IP 无效，仍用 TCP 来源地址")
    void untrustedSourceIgnoresHeader() {
        ClientIpResolver resolver = new ClientIpResolver("172.16.0.0/12", "");
        assertEquals("203.0.113.9", resolver.resolve(request("203.0.113.9", "1.2.3.4")));
    }

    @Test
    @DisplayName("未配置受信代理时谁都不信（默认）")
    void emptyConfigNeverTrusts() {
        ClientIpResolver resolver = new ClientIpResolver("", "");
        assertEquals("127.0.0.1", resolver.resolve(request("127.0.0.1", "1.2.3.4")));
    }

    @Test
    @DisplayName("IPv4-mapped IPv6 还原后仍能命中受信网段")
    void ipv4MappedIpv6() {
        ClientIpResolver resolver = new ClientIpResolver("172.16.0.0/12", "");
        assertEquals("1.2.3.4", resolver.resolve(request("::ffff:172.18.0.5", "1.2.3.4")));
    }

    @Test
    @DisplayName("带换行的伪造头被丢弃，不会进入日志")
    void maliciousHeaderRejected() {
        ClientIpResolver resolver = new ClientIpResolver("172.16.0.0/12", "");
        assertEquals("172.18.0.5",
                resolver.resolve(request("172.18.0.5", "1.2.3.4\nX-Injected: 1")));
    }

    @Test
    @DisplayName("CIDR 边界：172.31.255.255 在网段内，172.32.0.1 不在")
    void cidrBoundary() {
        assertTrue(new ClientIpResolver("172.16.0.0/12", "").isTrusted("172.31.255.255"));
        assertFalse(new ClientIpResolver("172.16.0.0/12", "").isTrusted("172.32.0.1"));
    }

    @Test
    @DisplayName("配置了共享密钥后，缺少密钥头的请求即使来自受信网段也不采信转发头")
    void missingProxySecretFallsBack() {
        ClientIpResolver resolver = new ClientIpResolver("172.16.0.0/12", "s3cret");
        assertEquals("172.18.0.5", resolver.resolve(request("172.18.0.5", "1.2.3.4")));
    }

    @Test
    @DisplayName("携带正确共享密钥的代理请求才采用 X-Real-IP")
    void correctProxySecretTrusted() {
        ClientIpResolver resolver = new ClientIpResolver("172.16.0.0/12", "s3cret");
        MockHttpServletRequest req = request("172.18.0.5", "1.2.3.4");
        req.addHeader("X-Proxy-Secret", "s3cret");
        assertEquals("1.2.3.4", resolver.resolve(req));
    }

    @Test
    @DisplayName("非法配置被忽略，不会意外放行")
    void invalidConfigIgnored() {
        ClientIpResolver resolver = new ClientIpResolver("not-an-ip,172.16.0.0/99", "");
        assertFalse(resolver.isTrusted("172.18.0.5"));
    }
}
