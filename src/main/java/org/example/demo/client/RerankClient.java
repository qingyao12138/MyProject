package org.example.demo.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
     * 熔断时长：失败后这段时间内直接走降级逻辑
     */
    private static final long CIRCUIT_OPEN_MS = 30_000L;

    private final RagProperties properties;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(1000))
            .build();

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

        try {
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
            warned = false;
            return scores;
        } catch (Exception e) {
            openCircuit();
            log.warn("重排服务调用失败，本次降级为特征重排：{}", e.toString());
            return null;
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
