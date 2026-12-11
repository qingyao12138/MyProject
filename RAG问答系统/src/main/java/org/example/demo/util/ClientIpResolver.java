package org.example.demo.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 解析真实客户端 IP。
 * <p>
 * 测评报告 SEC-05：原来的实现"只要 TCP 来源在私网段就信任 X-Real-IP"，
 * 于是本机/同网段任何人都能自己写一个头来绕过限流。正确做法是**显式配置受信代理**：
 * 只有请求确实来自反向代理（nginx 容器的网段）时，才采信它写入的转发头；
 * 其余情况一律用 {@code request.getRemoteAddr()}。
 * <p>
 * 配置为空（默认）表示"谁都不信"。Docker 部署时通过 {@code TRUSTED_PROXIES}
 * 传入 compose 网段（如 {@code 172.16.0.0/12}），直接访问 8080 的请求不在该网段，
 * 伪造头不会改变限流计数。
 */
@Component
public class ClientIpResolver {

    /** 单个地址字符串的合理上限，防止超长头污染日志/内存 */
    private static final int MAX_ADDRESS_LENGTH = 64;

    /** 代理共享密钥的请求头。直连 8080 的客户端不知道这个值，因此伪造 X-Real-IP 无效 */
    private static final String SECRET_HEADER = "X-Proxy-Secret";

    private final List<Cidr> trustedProxies = new ArrayList<>();

    private final String proxySecret;

    public ClientIpResolver(@Value("${security.trusted-proxies:}") String trustedProxiesCsv,
                            @Value("${security.proxy-secret:}") String proxySecret) {
        this.proxySecret = proxySecret == null ? "" : proxySecret.trim();
        if (trustedProxiesCsv == null || trustedProxiesCsv.isBlank()) {
            return;
        }
        for (String raw : trustedProxiesCsv.split(",")) {
            Cidr cidr = Cidr.parse(raw.trim());
            if (cidr != null) {
                trustedProxies.add(cidr);
            }
        }
    }

    /**
     * 取客户端地址：受信代理 → 转发头；否则 → TCP 来源地址。
     */
    public String resolve(HttpServletRequest request) {
        String remote = normalize(request.getRemoteAddr());
        if (!isTrusted(remote)) {
            return remote;
        }
        // 仅网段不够：Docker 端口映射下，直连宿主 8080 的请求来源也是网桥网关，
        // 与 nginx 同网段。必须再校验只有 nginx 才知道的共享密钥。
        if (!proxySecret.isEmpty() && !proxySecret.equals(request.getHeader(SECRET_HEADER))) {
            return remote;
        }
        String realIp = sanitize(request.getHeader("X-Real-IP"));
        if (realIp != null) {
            return realIp;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            // XFF 是逗号分隔链，第一段是原始客户端
            String first = sanitize(forwarded.split(",")[0]);
            if (first != null) {
                return first;
            }
        }
        return remote;
    }

    /** 判断地址是否落在任一受信代理网段（供单测直接调用） */
    public boolean isTrusted(String address) {
        String normalized = normalize(address);
        for (Cidr cidr : trustedProxies) {
            if (cidr.contains(normalized)) {
                return true;
            }
        }
        return false;
    }

    /**
     * IPv4-mapped IPv6（::ffff:172.18.0.5）在 Docker 里很常见，先还原成 IPv4 再比较。
     */
    static String normalize(String address) {
        if (address == null) {
            return "";
        }
        String value = address.trim();
        if (value.regionMatches(true, 0, "::ffff:", 0, 7)) {
            value = value.substring(7);
        }
        return value;
    }

    /**
     * 只接受看起来像 IP 的字符串：转发头由客户端可控，绝不能让换行/空格进入日志或 MDC。
     */
    static String sanitize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_ADDRESS_LENGTH) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            boolean allowed = Character.isDigit(c) || c == '.' || c == ':' || c == '%'
                    || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!allowed) {
                return null;
            }
        }
        return trimmed;
    }

    /** 极简 IPv4 CIDR（A.B.C.D/prefix）；IPv6 只支持精确匹配 */
    private static final class Cidr {

        private final long network;
        private final int prefix;
        private final String exact;

        private Cidr(long network, int prefix, String exact) {
            this.network = network;
            this.prefix = prefix;
            this.exact = exact;
        }

        static Cidr parse(String text) {
            if (text == null || text.isBlank()) {
                return null;
            }
            String value = text.trim();
            int slash = value.indexOf('/');
            if (slash < 0) {
                return new Cidr(0, 0, normalize(value));
            }
            String ipPart = value.substring(0, slash);
            int prefix;
            try {
                prefix = Integer.parseInt(value.substring(slash + 1));
            } catch (NumberFormatException e) {
                return null;
            }
            long ip = ipv4ToLong(ipPart);
            if (ip < 0 || prefix < 0 || prefix > 32) {
                return null;
            }
            long mask = prefix == 0 ? 0 : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
            return new Cidr(ip & mask, prefix, null);
        }

        boolean contains(String address) {
            String value = normalize(address);
            if (exact != null) {
                return exact.equalsIgnoreCase(value);
            }
            long ip = ipv4ToLong(value);
            if (ip < 0) {
                return false;
            }
            long mask = prefix == 0 ? 0 : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
            return (ip & mask) == network;
        }

        private static long ipv4ToLong(String ip) {
            String[] parts = ip.split("\\.");
            if (parts.length != 4) {
                return -1;
            }
            long result = 0;
            for (String part : parts) {
                int octet;
                try {
                    octet = Integer.parseInt(part);
                } catch (NumberFormatException e) {
                    return -1;
                }
                if (octet < 0 || octet > 255) {
                    return -1;
                }
                result = (result << 8) | octet;
            }
            return result;
        }
    }
}
