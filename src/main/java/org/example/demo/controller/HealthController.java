package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.common.Result;
import org.example.demo.config.RagProperties;
import org.example.demo.service.ModelGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 依赖自检：一条请求看清「系统到底还能不能答」。
 * <p>
 * 为什么要这个接口：这个系统有四处在容器外，任何一处挂掉的表现都是**用户问什么都答不上来**，
 * 而错误信息要么被吞进 400，要么只在日志里打一行 warn。
 * <ul>
 *   <li>PostgreSQL（容器内，但恢复 dump 期间会短暂不可写）</li>
 *   <li>Ollama：bge-m3 负责向量化、qwen2.5 负责生成。<b>模型目录不对时它照样启动</b>，
 *       只是 /api/tags 为空，检索侧静默 400——这是本项目最难查的一次故障</li>
 *   <li>rerank 服务：挂了会降级到特征加权，效果变差但能答，属于"不报错的降级"</li>
 *   <li>ocr 服务：只在扫描件入库时用到，平时挂了不影响问答</li>
 * </ul>
 * 所以这里逐项探测并给出 overall 结论，把"降级"和"不可用"分开说清楚。
 * <p>
 * 阈值刻意设得很短（2 秒）：自检本身不能成为新的故障点。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class HealthController {

    /**
     * 判定"不可用"的组件：缺失任何一个，问答链路必然失败
     */
    private static final List<String> CRITICAL = List.of("database", "ollama-embedding", "ollama-chat");

    private final JdbcTemplate jdbcTemplate;
    private final RagProperties properties;
    private final ModelGateway modelGateway;

    @Value("${spring.ai.ollama.base-url:http://localhost:11434}")
    private String ollamaBaseUrl;

    @Value("${spring.ai.ollama.chat.options.model:qwen2.5:7b}")
    private String chatModel;

    @Value("${spring.ai.ollama.embedding.options.model:bge-m3}")
    private String embeddingModel;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    /**
     * 探活结果缓存时长。
     * <p>
     * 这个接口是匿名的，且每次要外呼 4 个依赖。依赖变慢时（正是最需要探活的时候），
     * 单次请求会把一个 Tomcat 线程钉住最多 8 秒；限流给的是 600 次/分，
     * 十几 rps 就能把线程池占满——一个「健康检查」反而成了最容易打垮系统的入口。
     * 缓存 5 秒后，同样的压力下每秒只真正探测一次。
     */
    private static final long CACHE_MS = 5000;

    /** 单个探测任务的等待上限。四路并行，最坏总耗时也在这个量级 */
    private static final long PROBE_TIMEOUT_SECONDS = 3;

    private static final ExecutorService PROBE_POOL = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "health-probe");
        thread.setDaemon(true);
        return thread;
    });

    private volatile Map<String, Object> cached;
    private volatile long cachedAt;

    /**
     * 公开探活：只返回总体状态，不暴露内部依赖地址、模型名与耗时（测评 SEC-14）。
     * 监控与部署脚本只需要判断 200/503，这些信息对它们没有价值，对攻击者却很有用。
     */
    @GetMapping("/api/health")
    public ResponseEntity<Result<Map<String, Object>>> health() {
        Map<String, Object> snapshot = cachedSnapshot();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", snapshot.get("status"));
        data.put("time", snapshot.get("time"));

        // 关键依赖挂了就返回 503，让外部监控（以及 docker healthcheck）能直接判断；
        // 只是降级时仍返回 200，因为系统还能答，不该触发重启
        return "DOWN".equals(data.get("status"))
                ? ResponseEntity.status(503).body(Result.success(data))
                : ResponseEntity.ok(Result.success(data));
    }

    /**
     * 详细自检：保留原来的 components / hint / 耗时，供「系统状态」页使用。
     * 需要 system:view 权限（SecurityConfig 限制），匿名请求拿不到内网拓扑。
     */
    @GetMapping("/api/health/details")
    public ResponseEntity<Result<Map<String, Object>>> details() {
        Map<String, Object> data = cachedSnapshot();
        return "DOWN".equals(data.get("status"))
                ? ResponseEntity.status(503).body(Result.success(data))
                : ResponseEntity.ok(Result.success(data));
    }

    /**
     * 取缓存快照；过期则重新探测。
     * <p>
     * 同步方法：过期瞬间只让一个请求去探测，其余请求等它出结果后一起读缓存，
     * 而不是各自发起一轮外呼。
     */
    private synchronized Map<String, Object> cachedSnapshot() {
        long now = System.currentTimeMillis();
        if (cached != null && now - cachedAt < CACHE_MS) {
            Map<String, Object> copy = new LinkedHashMap<>(cached);
            copy.put("cached", true);
            copy.put("ageMs", now - cachedAt);
            return copy;
        }
        Map<String, Object> fresh = probe();
        cached = fresh;
        cachedAt = now;
        Map<String, Object> copy = new LinkedHashMap<>(fresh);
        copy.put("cached", false);
        copy.put("ageMs", 0);
        return copy;
    }

    /**
     * 四路并行探测。原来顺序执行，最坏 4 × 2 秒；并行后总耗时取决于最慢的一路。
     */
    private Map<String, Object> probe() {
        long start = System.currentTimeMillis();

        CompletableFuture<Map<String, Object>> dbFuture =
                CompletableFuture.supplyAsync(this::checkDatabase, PROBE_POOL);
        // 两次探测合并成一次 HTTP：/api/tags 里同时看得到向量模型和生成模型
        CompletableFuture<List<Map<String, Object>>> ollamaFuture =
                CompletableFuture.supplyAsync(this::checkOllama, PROBE_POOL);
        CompletableFuture<Map<String, Object>> rerankFuture = CompletableFuture.supplyAsync(
                () -> checkHttpService("rerank", trimPath(properties.getHybrid().getRerank().getModelUrl()), false),
                PROBE_POOL);
        CompletableFuture<Map<String, Object>> ocrFuture = CompletableFuture.supplyAsync(
                () -> checkHttpService("ocr", trimPath(properties.getOcr().getUrl()), false),
                PROBE_POOL);

        List<Map<String, Object>> components = new ArrayList<>();
        components.add(awaitOne(dbFuture, "database"));
        components.addAll(awaitList(ollamaFuture));
        components.add(awaitOne(rerankFuture, "rerank"));
        components.add(awaitOne(ocrFuture, "ocr"));
        // 这个不探测（探测要花额度），只读网关的熔断状态，几乎零耗时
        components.add(checkModelFallback());

        boolean criticalDown = components.stream()
                .anyMatch(item -> CRITICAL.contains(String.valueOf(item.get("name")))
                        && !"UP".equals(item.get("status")));
        boolean anyDown = components.stream().anyMatch(item -> !"UP".equals(item.get("status")));
        String overall = criticalDown ? "DOWN" : anyDown ? "DEGRADED" : "UP";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", overall);
        data.put("time", LocalDateTime.now().toString());
        data.put("costMs", System.currentTimeMillis() - start);
        data.put("components", components);
        data.put("hint", hint(overall));
        return data;
    }

    private Map<String, Object> awaitOne(CompletableFuture<Map<String, Object>> future, String name) {
        try {
            return future.get(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            return downItem(name, "探测超时或失败：" + rootMessage(e));
        }
    }

    private List<Map<String, Object>> awaitList(CompletableFuture<List<Map<String, Object>>> future) {
        try {
            return future.get(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            String detail = "探测超时或失败：" + rootMessage(e);
            return List.of(downItem("ollama-embedding", detail), downItem("ollama-chat", detail));
        }
    }

    private Map<String, Object> downItem(String name, String detail) {
        Map<String, Object> item = base(name, 0);
        item.put("status", "DOWN");
        item.put("detail", detail);
        return item;
    }

    private Map<String, Object> checkDatabase() {
        long t = System.currentTimeMillis();
        Map<String, Object> item = base("database", System.currentTimeMillis() - t);
        try {
            Integer one = jdbcTemplate.queryForObject("select 1", Integer.class);
            item.put("status", one != null && one == 1 ? "UP" : "DOWN");
            item.put("detail", "PostgreSQL 可读写");
        } catch (Exception e) {
            item.put("status", "DOWN");
            item.put("detail", "连接失败：" + rootMessage(e));
        }
        item.put("costMs", System.currentTimeMillis() - t);
        return item;
    }

    /**
     * 一次 /api/tags 同时判两个模型。分成两条是为了让报错能直接指向"缺哪个模型"，
     * 而不是笼统地说 Ollama 挂了。
     */
    private List<Map<String, Object>> checkOllama() {
        long t = System.currentTimeMillis();
        List<Map<String, Object>> items = new ArrayList<>();
        String body;
        try {
            body = get(ollamaBaseUrl + "/api/tags");
        } catch (Exception e) {
            for (String name : List.of("ollama-embedding", "ollama-chat")) {
                Map<String, Object> item = base(name, System.currentTimeMillis() - t);
                item.put("status", "DOWN");
                item.put("detail", "Ollama 不可达（" + ollamaBaseUrl + "）：" + rootMessage(e));
                items.add(item);
            }
            return items;
        }
        // 本地优先时，真正的对话模型是 rag.model.fallback-model（直连 /api/chat 那个），
        // 不是 Spring AI 的 spring.ai.ollama.chat.model —— 后者在本模式下根本不会被调用
        String activeChatModel = properties.getModel().isLocalFirst()
                ? properties.getModel().getFallbackModel() : chatModel;
        for (String[] pair : new String[][]{{"ollama-embedding", embeddingModel}, {"ollama-chat", activeChatModel}}) {
            Map<String, Object> item = base(pair[0], System.currentTimeMillis() - t);
            // tags 里模型名带标签后缀（bge-m3:latest），用去标签的名字做包含匹配
            boolean present = body.contains("\"" + pair[1]) || body.contains("/" + pair[1]);
            item.put("status", present ? "UP" : "DOWN");
            item.put("detail", present
                    ? "模型 " + pair[1] + " 已加载"
                    : "模型 " + pair[1] + " 不存在。常见原因：Ollama 未带 OLLAMA_MODELS 启动，模型目录指错了");
            items.add(item);
        }
        return items;
    }

    /**
     * rerank / ocr 都是「GET /health 返回 200 即视为存活」，不解析内容——它们各自有自己的版本信息
     */
    private Map<String, Object> checkHttpService(String name, String baseUrl, boolean critical) {
        long t = System.currentTimeMillis();
        Map<String, Object> item = base(name, 0);
        item.put("critical", critical);
        try {
            get(baseUrl + "/health");
            item.put("status", "UP");
            item.put("detail", "存活（" + baseUrl + "）");
        } catch (Exception e) {
            item.put("status", "DOWN");
            item.put("detail", "不可达（" + baseUrl + "）：" + rootMessage(e)
                    + ("rerank".equals(name) ? "，检索会降级到特征加权" : "，扫描件入库会失败"));
        }
        item.put("costMs", System.currentTimeMillis() - t);
        return item;
    }

    /**
     * 对话模型的运行时状态。不主动探测（探测要花额度），只看网关里的熔断状态：
     * 熔断中说明最近一次调用被云端拒了、正在走本地兜底 —— 系统还能答，但答案质量会降。
     * <p>
     * 本地优先模式下没有"熔断"这回事（根本不碰云端），这里如实报告当前用的模型与思考开关。
     * <p>
     * 降级正好落在既有的 DEGRADED 语义上：非关键组件不可用时 overall 记 DEGRADED，
     * 仍返回 200（不能因为降级就触发容器重启）。
     */
    private Map<String, Object> checkModelFallback() {
        Map<String, Object> item = base("chat-model", 0);
        Map<String, Object> stats = modelGateway.stats();
        String think = "off".equals(String.valueOf(stats.get("think")))
                ? "，思考已关" : "，思考档位 " + stats.get("think");
        if (Boolean.TRUE.equals(stats.get("localFirst"))) {
            item.put("status", "UP");
            item.put("detail", "本地优先：" + stats.get("fallbackModel") + think + "，云端未启用");
            return item;
        }
        boolean degraded = Boolean.TRUE.equals(stats.get("degraded"));
        item.put("status", degraded ? "DEGRADED" : "UP");
        item.put("detail", degraded
                ? "云端模型不可用（" + abbreviate(String.valueOf(stats.get("lastFailure")))
                        + "），已切本地 " + stats.get("fallbackModel") + " 兜底，答案质量会下降"
                : "云端模型正常" + (Boolean.TRUE.equals(stats.get("fallbackEnabled"))
                        ? "，本地 " + stats.get("fallbackModel") + " 待命" : "，兜底已关闭"));
        return item;
    }

    private static String abbreviate(String text) {
        return text == null || text.length() <= 60 ? text : text.substring(0, 60) + "…";
    }

    private Map<String, Object> base(String name, long cost) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", name);
        item.put("critical", CRITICAL.contains(name));
        item.put("costMs", cost);
        return item;
    }

    private String get(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        return response.body();
    }

    /**
     * 配置里给的是 .../rerank 这种具体接口，探活要退到它的根路径
     */
    private static String trimPath(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        int index = url.indexOf("/", url.indexOf("//") + 2);
        return index > 0 ? url.substring(0, index) : url;
    }

    private static String hint(String overall) {
        return switch (overall) {
            case "UP" -> "全部依赖正常";
            case "DEGRADED" -> "问答可用，但有非关键依赖不可用（效果会打折）";
            default -> "关键依赖不可用，问答会失败。先看 components 里哪个 status=DOWN";
        };
    }

    private static String rootMessage(Throwable e) {
        Throwable cursor = e;
        while (cursor.getCause() != null && cursor.getCause() != cursor) {
            cursor = cursor.getCause();
        }
        return cursor.getClass().getSimpleName() + ": " + cursor.getMessage();
    }
}
