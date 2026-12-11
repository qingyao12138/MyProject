package org.example.demo.client;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * bge-reranker 重排服务的客户端。
 * <p>
 * 用 JDK 自带的 HttpClient，不引入额外 HTTP 客户端依赖。
 * 服务挂掉、超时或返回异常时不做重试，直接降级到特征重排——
 * 重排只是提分项，不应该因为它让问答整体失败。降级后熔断 30 秒，
 * 避免每个请求都白等一次超时。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RerankClient {

    /**
     * 熔断时长：连续失败达到阈值后，这段时间内直接走降级逻辑
     */
    private static final long CIRCUIT_OPEN_MS = 10_000L;

    /**
     * 连续失败几次才熔断。单次超时可能只是 CPU 抖动，
     * 一失败就封 30 秒会让并发下所有请求都吃到降级（压测里出现过）。
     */
    private static final int FAIL_THRESHOLD = 2;

    /**
     * 同时允许几个重排请求打到重排服务。
     * 重排服务是单进程 ONNX（CPU 推理），并发打太多只会互相抢核、
     * 每个请求都变慢然后一起超时——压测并发 8 时正是这样降级的。
     * 这里排在客户端做，第四条起最多等 3 秒，等不到就本次降级，不拖垮问答。
     */
    private static final int MAX_CONCURRENT = 4;
    private static final long QUEUE_WAIT_MS = 5_000L;

    private final RagProperties properties;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(1000))
            .build();

    private final Semaphore permits = new Semaphore(MAX_CONCURRENT, true);
    private final AtomicInteger consecutiveFailures = new AtomicInteger();

    private volatile long circuitOpenUntil = 0L;
    private volatile boolean warned = false;

    /**
     * 当前是否可以调用重排服务
     */
    public boolean isAvailable() {
        RagProperties.Rerank config = properties.getHybrid().getRerank();
        return config.isModelEnabled() && System.currentTimeMillis() > circuitOpenUntil;
    }

    /**
     * 给每个候选段落打相关度分。
     *
     * @return 与 documents 等长的分数列表；不可用或调用失败返回 null
     */
    public List<Double> score(String query, List<String> documents) {
        if (!isAvailable() || documents.isEmpty()) {
            return null;
        }
        RagProperties.Rerank config = properties.getHybrid().getRerank();

        boolean acquired = false;
        try {
            // 排队拿许可：拿不到只影响本次（降级），不算服务故障，不进熔断计数
            acquired = permits.tryAcquire(QUEUE_WAIT_MS, TimeUnit.MILLISECONDS);
            if (!acquired) {
                log.warn("重排排队超过 {}ms，本次降级为特征重排", QUEUE_WAIT_MS);
                return null;
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("query", query);
            payload.put("documents", documents);

            HttpRequest request = HttpRequest.newBuilder(URI.create(config.getModelUrl()))
                    .timeout(Duration.ofMillis(config.getTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() != 200) {
                throw new IllegalStateException("HTTP " + response.statusCode());
            }

            JsonNode root = objectMapper.readTree(response.body());
            List<Double> scores = new ArrayList<>(java.util.Collections.nCopies(documents.size(), 0d));
            for (JsonNode item : root.path("results")) {
                int index = item.path("index").asInt(-1);
                if (index >= 0 && index < scores.size()) {
                    scores.set(index, item.path("score").asDouble());
                }
            }
            consecutiveFailures.set(0);
            warned = false;
            return scores;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            // 只有真正的调用失败才计数；连续失败达到阈值才熔断
            if (consecutiveFailures.incrementAndGet() >= FAIL_THRESHOLD) {
                openCircuit();
            }
            log.warn("重排服务调用失败，本次降级为特征重排（连续失败 {} 次）：{}",
                    consecutiveFailures.get(), e.toString());
            return null;
        } finally {
            if (acquired) {
                permits.release();
            }
        }
    }

    private void openCircuit() {
        circuitOpenUntil = System.currentTimeMillis() + CIRCUIT_OPEN_MS;
        if (!warned) {
            warned = true;
            log.warn("重排服务不可用，{} 秒内不再尝试", CIRCUIT_OPEN_MS / 1000);
        }
    }
}
