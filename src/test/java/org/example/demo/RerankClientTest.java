package org.example.demo;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.example.demo.client.RerankClient;
import org.example.demo.config.RagProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 重排客户端白盒测试。
 * <p>
 * 用 JDK 内置的 HttpServer 起一个本地假重排服务，把外部依赖变成可控变量，
 * 覆盖正常返回、服务 500、连接拒绝、超时熔断、开关关闭等全部分支。
 * <p>
 * 重点验证降级语义：任何异常路径都必须返回 null（让上层走特征重排），
 * 且失败后熔断 30 秒，期间不再发起请求——否则每个问答请求都要白等一次超时。
 */
class RerankClientTest {

    private HttpServer server;
    private RagProperties properties;
    private RerankClient client;
    private final ObjectMapper mapper = JsonMapper.builder().build();
    private final AtomicInteger hitCount = new AtomicInteger();

    /** 假服务收到的请求体，用于断言调用参数 */
    private volatile String lastRequestBody;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(null);
        properties = new RagProperties();
        RagProperties.Hybrid hybrid = new RagProperties.Hybrid();
        RagProperties.Rerank rerank = new RagProperties.Rerank();
        rerank.setModelUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/rerank");
        rerank.setTimeoutMs(2000);
        hybrid.setRerank(rerank);
        properties.setHybrid(hybrid);
        client = new RerankClient(properties, mapper);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** 注册一个返回固定 JSON 的处理器 */
    private void stubResponse(int status, String body) {
        server.createContext("/rerank", ex -> {
            hitCount.incrementAndGet();
            lastRequestBody = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, out.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(out);
            }
        });
        server.start();
    }

    private List<String> docs(int n) {
        return java.util.Collections.nCopies(n, "候选段落");
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("正常返回路径")
    class Success {

        @Test
        @DisplayName("按 index 回填分数，长度与候选一致")
        void fillsScoresByIndex() {
            stubResponse(200, "{\"results\":[{\"index\":0,\"score\":0.99},"
                    + "{\"index\":2,\"score\":0.5}]}");
            List<Double> scores = client.score("查询词", docs(3));
            assertNotNull(scores);
            assertEquals(3, scores.size());
            assertEquals(0.99, scores.get(0), 1e-6);
            assertEquals(0.0, scores.get(1), 1e-6);   // 未返回的保持默认 0
            assertEquals(0.5, scores.get(2), 1e-6);
        }

        @Test
        @DisplayName("请求体带 query 与 documents 两个字段")
        void sendsCorrectPayload() {
            stubResponse(200, "{\"results\":[{\"index\":0,\"score\":0.9}]}");
            client.score("校园卡补办", List.of("段落一", "段落二"));
            assertNotNull(lastRequestBody);
            assertTrue(lastRequestBody.contains("\"query\""));
            assertTrue(lastRequestBody.contains("校园卡补办"));
            assertTrue(lastRequestBody.contains("段落一"));
            assertTrue(lastRequestBody.contains("段落二"));
        }

        @Test
        @DisplayName("乱序返回的 index 也能落到正确位置")
        void outOfOrderResults() {
            stubResponse(200, "{\"results\":[{\"index\":2,\"score\":0.3},"
                    + "{\"index\":0,\"score\":0.8}]}");
            List<Double> scores = client.score("查询", docs(3));
            assertEquals(0.8, scores.get(0), 1e-6);
            assertEquals(0.3, scores.get(2), 1e-6);
        }

        @Test
        @DisplayName("单个候选也能正常打分")
        void singleDocument() {
            stubResponse(200, "{\"results\":[{\"index\":0,\"score\":0.77}]}");
            List<Double> scores = client.score("查询", List.of("只有一段"));
            assertEquals(List.of(0.77), scores);
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("降级与熔断")
    class Degradation {

        @Test
        @DisplayName("服务返回 500 时降级返回 null")
        void http500() {
            stubResponse(500, "internal error");
            assertNull(client.score("查询", docs(2)));
        }

        @Test
        @DisplayName("服务返回 400 时降级返回 null")
        void http400() {
            stubResponse(400, "bad request");
            assertNull(client.score("查询", docs(2)));
        }

        @Test
        @DisplayName("响应体不是合法 JSON 时降级返回 null")
        void malformedJson() {
            stubResponse(200, "这不是 JSON");
            assertNull(client.score("查询", docs(2)));
        }

        @Test
        @DisplayName("响应缺少 results 字段时返回全 0 而不抛异常")
        void missingResultsField() {
            stubResponse(200, "{\"other\":1}");
            List<Double> scores = client.score("查询", docs(2));
            assertNotNull(scores);
            assertEquals(List.of(0.0, 0.0), scores);
        }

        @Test
        @DisplayName("index 越界的条目被忽略")
        void indexOutOfRangeIgnored() {
            stubResponse(200, "{\"results\":[{\"index\":0,\"score\":0.9},"
                    + "{\"index\":99,\"score\":0.1}]}");
            List<Double> scores = client.score("查询", docs(2));
            assertNotNull(scores);
            assertEquals(0.9, scores.get(0), 1e-6);
            assertEquals(0.0, scores.get(1), 1e-6);
        }

        @Test
        @DisplayName("index 缺失（-1）的条目被忽略")
        void missingIndexIgnored() {
            stubResponse(200, "{\"results\":[{\"score\":0.9}]}");
            List<Double> scores = client.score("查询", docs(2));
            assertNotNull(scores);
            assertEquals(0.0, scores.get(0), 1e-6);
        }

        @Test
        @DisplayName("连接被拒（服务未启动）时降级返回 null")
        void connectionRefused() throws IOException {
            // 不起服务，直接指向一个没有监听的端口
            RagProperties.Rerank rerank = properties.getHybrid().getRerank();
            rerank.setModelUrl("http://127.0.0.1:1/rerank");
            assertNull(client.score("查询", docs(2)));
        }

        @Test
        @DisplayName("一次失败后熔断打开，期间不再发起请求")
        void circuitOpensAfterFailure() {
            stubResponse(500, "error");
            assertNull(client.score("查询", docs(2)));
            assertEquals(1, hitCount.get());
            // 熔断期内第二次调用直接降级，不打服务
            assertNull(client.score("查询", docs(2)));
            assertEquals(1, hitCount.get(), "熔断期内不应再发起请求");
        }

        @Test
        @DisplayName("熔断打开后 isAvailable 返回 false")
        void isAvailableAfterFailure() {
            assertTrue(client.isAvailable());
            stubResponse(500, "error");
            client.score("查询", docs(2));
            assertFalse(client.isAvailable());
        }

        @Test
        @DisplayName("超时同样触发熔断")
        void timeoutOpensCircuit() {
            // 处理器睡眠超过客户端 2s 超时
            server.createContext("/rerank", ex -> {
                hitCount.incrementAndGet();
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                byte[] out = "{}".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(200, out.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(out);
                }
            });
            server.start();
            RagProperties.Rerank rerank = properties.getHybrid().getRerank();
            rerank.setTimeoutMs(500);
            assertNull(client.score("查询", docs(2)));
            assertFalse(client.isAvailable());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("前置条件短路")
    class ShortCircuit {

        @Test
        @DisplayName("候选为空时直接返回 null，不发请求")
        void emptyDocuments() {
            stubResponse(200, "{\"results\":[]}");
            assertNull(client.score("查询", List.of()));
            assertEquals(0, hitCount.get(), "不应发起请求");
        }

        @Test
        @DisplayName("模型开关关闭时直接返回 null")
        void modelDisabled() {
            stubResponse(200, "{\"results\":[{\"index\":0,\"score\":0.9}]}");
            properties.getHybrid().getRerank().setModelEnabled(false);
            assertFalse(client.isAvailable());
            assertNull(client.score("查询", docs(2)));
            assertEquals(0, hitCount.get(), "不应发起请求");
        }

        @Test
        @DisplayName("开关打开且未熔断时可用")
        void availableByDefault() {
            assertTrue(client.isAvailable());
        }
    }
}
