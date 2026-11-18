package org.example.demo.service.impl;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.example.demo.service.SystemMetricsService;
import org.example.demo.util.QueryCache;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

/**
 * 运行时指标聚合。
 * <p>
 * 数据来源刻意分成两类：
 * <ul>
 *   <li><b>接口请求量与耗时</b>：Actuator 自动埋点的 {@code http.server.requests}。
 *       不在业务代码里手工计时——那样每加一个接口就要记得加一行，迟早漏。</li>
 *   <li><b>JVM 与缓存</b>：ManagementFactory 与 QueryCache 的进程内计数，零额外开销。</li>
 * </ul>
 * 没有引入 Prometheus 抓取端：单机毕设场景下，一个聚合接口 + 页面足够，
 * 多一个时序库只会多一处要维护的东西。
 */
@Service
@RequiredArgsConstructor
public class SystemMetricsServiceImpl implements SystemMetricsService {

    private final MeterRegistry meterRegistry;
    private final QueryCache queryCache;

    @Override
    public Map<String, Object> snapshot() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("time", LocalDateTime.now().toString());
        data.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        data.put("memory", memory());
        data.put("cpuPercent", processCpuPercent());
        data.put("threads", ManagementFactory.getThreadMXBean().getThreadCount());
        data.put("http", httpEndpoints());
        data.put("cache", queryCache.stats());
        return data;
    }

    private Map<String, Object> memory() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long usedMb = heap.getUsed() / 1024 / 1024;
        long committedMb = heap.getCommitted() / 1024 / 1024;
        long maxMb = heap.getMax() > 0 ? heap.getMax() / 1024 / 1024 : -1;

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("usedMb", usedMb);
        map.put("committedMb", committedMb);
        map.put("maxMb", maxMb);
        // maxMb = -1 表示 JVM 没设上限（容器里由 cgroup 限制），此时不编造百分比
        map.put("usagePercent", maxMb > 0 ? round1(usedMb * 100.0 / maxMb) : 0);
        return map;
    }

    /**
     * 进程 CPU 占用（不是整机）。返回 -1 表示当前 JVM 拿不到该指标，
     * 前端据此显示「—」而不是画一个假的 0%。
     */
    private double processCpuPercent() {
        java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        if (os instanceof com.sun.management.OperatingSystemMXBean sun) {
            double load = sun.getProcessCpuLoad();
            return load < 0 ? -1 : round1(load * 100);
        }
        return -1;
    }

    /**
     * 按 URI 聚合接口指标。Actuator 的 Timer 是按「URI 模板 + 方法 + 状态码」分条记录的，
     * 同一个接口会散成多条（200 一条、500 一条），这里合并成一个接口一行。
     */
    private List<Map<String, Object>> httpEndpoints() {
        record Acc(long count, long errors, double totalMs, double maxMs) {
        }

        Map<String, Acc> byUri = new TreeMap<>();
        for (Timer timer : meterRegistry.find("http.server.requests").timers()) {
            String uri = timer.getId().getTag("uri");
            long count = timer.count();
            // UNKNOWN 是 Spring Boot 对「没匹配到任何路由」的请求打的 tag（404 等），
            // 展示出来没有意义，反而挤占真正接口的位置
            if (uri == null || "UNKNOWN".equals(uri) || count == 0) {
                continue;
            }
            String status = timer.getId().getTag("status");
            long errors = status != null && status.startsWith("5") ? count : 0;
            double totalMs = timer.totalTime(TimeUnit.MILLISECONDS);
            double maxMs = timer.max(TimeUnit.MILLISECONDS);

            byUri.merge(uri, new Acc(count, errors, totalMs, maxMs),
                    (a, b) -> new Acc(a.count + b.count, a.errors + b.errors,
                            a.totalMs + b.totalMs, Math.max(a.maxMs, b.maxMs)));
        }

        List<Map<String, Object>> list = new ArrayList<>();
        byUri.forEach((uri, acc) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("uri", uri);
            item.put("count", acc.count());
            item.put("errors", acc.errors());
            item.put("avgMs", round1(acc.totalMs() / acc.count()));
            item.put("maxMs", round1(acc.maxMs()));
            list.add(item);
        });
        // 请求量降序：最热的接口排最前，一眼看到主要负载在哪
        list.sort((a, b) -> Long.compare(((Number) b.get("count")).longValue(),
                ((Number) a.get("count")).longValue()));
        return list;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
