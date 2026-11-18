package org.example.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 按窗口限流。**故意放在 Spring Security 之前**（{@code HIGHEST_PRECEDENCE + 10}）：
 * 登录接口的每次校验都要跑一次 BCrypt（约 100ms CPU），被爆破时先由这里挡掉，
 * 否则几十个并发就能把 CPU 打满，连带整站的问答都变慢。
 *
 * <p>三类规则，key 的取法不一样：
 * <ul>
 *   <li>登录 / 注册：按 <b>IP</b>。这时还没有 token，只能按来源地址算；</li>
 *   <li>问答：按 <b>token 哈希</b>。校园网大量用户共用同一个 NAT 出口，
 *       按 IP 算会让全班互相挤额度，一个人问满 20 次其他人全 429；</li>
 *   <li>其余接口：按 IP，给一个足够宽松的总量兜底，防脚本遍历。</li>
 * </ul>
 *
 * <p>计数器是进程内的固定窗口（不是令牌桶）：单机部署够用，也没有引入 Redis
 * 或 Bucket4j 的依赖。多实例部署时每个实例各算各的，额度会放大 N 倍——
 * 那时候要换成集中式计数，这里如实写清楚，避免以后误以为它是精确全局限流。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiRateLimitFilter extends OncePerRequestFilter {

    /** key 用 IP 还是用调用方身份 */
    private enum KeyBy {
        IP, CLIENT
    }

    private record Rule(String prefix, int limit, long windowMs, String label, KeyBy keyBy) {
    }

    /**
     * 顺序敏感：先匹配到的规则生效，所以具体的要排在 {@code /api/} 前面。
     * 额度按"演示 + 正常使用"定，不是按压测定——太松等于没限，太紧会误伤。
     */
    private static final List<Rule> RULES = List.of(
            // 健康检查给大额度：监控探活、部署脚本、我自己的验证都在打它
            new Rule("/api/health", 600, 60_000, "健康检查", KeyBy.IP),
            // 5 次/分钟：正常人不大会输错 5 次密码，爆破脚本会立刻撞墙
            new Rule("/api/auth/login", 5, 60_000, "登录", KeyBy.IP),
            new Rule("/api/auth/register", 3, 60_000, "注册", KeyBy.IP),
            // 问答要跑本地大模型，一次几十秒；20 次/分钟已经远超正常提问节奏。
            // 只匹配真正触发推理的两个接口：如果写成 "/api/chat/" 前缀，
            // 历史列表 / 会话列表也会被算进这 20 次，切换几次会话就把额度耗光了
            new Rule("/api/chat/ask", 20, 60_000, "问答", KeyBy.CLIENT),
            new Rule("/api/chat/stream", 20, 60_000, "问答", KeyBy.CLIENT),
            new Rule("/api/", 120, 60_000, "接口", KeyBy.IP)
    );

    private final ConcurrentHashMap<String, Counter> counters = new ConcurrentHashMap<>();
    private final AtomicLong ticks = new AtomicLong();

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 预检请求不计额度：浏览器每个跨域调用都会先发一次 OPTIONS，
        // 算进去的话正常页面刷新几次就被自己的预检打到 429
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        Rule rule = match(request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = rule.prefix() + "|"
                + (rule.keyBy() == KeyBy.CLIENT ? clientKey(request) : clientIp(request));
        long now = System.currentTimeMillis();
        Counter counter = counters.computeIfAbsent(key, k -> new Counter(now));

        int used;
        long resetInMs;
        synchronized (counter) {
            if (now - counter.windowStart >= rule.windowMs()) {
                counter.windowStart = now;
                counter.count = 0;
            }
            counter.count++;
            used = counter.count;
            resetInMs = rule.windowMs() - (now - counter.windowStart);
        }

        if (used > rule.limit()) {
            long retryAfter = Math.max(1, resetInMs / 1000);
            log.warn("限流命中：{} {} 第 {} 次超过 {} 次/{}s（key={}）",
                    rule.label(), request.getRequestURI(), used,
                    rule.limit(), rule.windowMs() / 1000, key);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            response.setContentType("application/json;charset=UTF-8");
            // 把"还要等多久"直接写在消息里：前端弹提示时能照抄，用户不用猜
            response.getWriter().write("{\"code\":429,\"message\":\"操作太频繁，请 "
                    + retryAfter + " 秒后再试\",\"data\":null}");
            return;
        }

        sweepIfNeeded(now);
        filterChain.doFilter(request, response);
    }

    private Rule match(String path) {
        if (path == null) {
            return null;
        }
        for (Rule rule : RULES) {
            if (path.startsWith(rule.prefix())) {
                return rule;
            }
        }
        return null;
    }

    /**
     * 用 token 哈希而不是解析 JWT：这里只需要"区分不同调用方"，
     * 不需要知道他是谁，也就不必在这一层验证签名（验证在后面的 JWT 过滤器做）
     */
    private String clientKey(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.length() > 20) {
            return "t:" + Integer.toHexString(authorization.hashCode());
        }
        return "ip:" + clientIp(request);
    }

    /**
     * 取真实来源 IP。只有请求来自内网（nginx 容器）时才信任 {@code X-Real-IP}，
     * 否则谁都能自己写一个头来伪造身份、绕过限流。
     */
    private String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (isPrivateAddress(remote)) {
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return realIp.trim();
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remote;
    }

    private boolean isPrivateAddress(String address) {
        if (address == null) {
            return false;
        }
        if (address.startsWith("127.") || address.startsWith("10.")
                || address.startsWith("192.168.")
                || "0:0:0:0:0:0:0:1".equals(address) || "::1".equals(address)) {
            return true;
        }
        // 172.16.0.0 ~ 172.31.255.255：只认这一段。别用 startsWith("172.2") 糊过去，
        // 172.2.x.x 是公网地址，认错了就等于允许任何人伪造 X-Real-IP
        if (address.startsWith("172.")) {
            String[] parts = address.split("\\.");
            if (parts.length >= 2) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }

    /**
     * 惰性清理：窗口过期的 key 不会自己消失，放着不管就是内存泄漏。
     * 每 1000 次请求扫一遍，代价摊薄到可以忽略，也不用起定时任务
     */
    private void sweepIfNeeded(long now) {
        if (ticks.incrementAndGet() % 1000 != 0) {
            return;
        }
        long longest = RULES.stream().mapToLong(Rule::windowMs).max().orElse(60_000);
        counters.entrySet().removeIf(entry -> now - entry.getValue().windowStart > longest * 2);
    }

    private static final class Counter {
        private long windowStart;
        private int count;

        private Counter(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
