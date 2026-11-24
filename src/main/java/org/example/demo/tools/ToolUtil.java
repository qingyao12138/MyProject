package org.example.demo.tools;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 评测工具链的公共件：HTTP、JSON、参数解析、同族标题判定、JDBC。
 * <p>
 * 这一层替代了旧 Python 工具里的三样东西：urllib（HttpClient）、
 * docker exec psql（JDBC 直连，顺带消灭了 Windows 下 psql 客户端编码的坑）、
 * 以及每个脚本各抄一份的 titleKey / sameFamily（现在直接复用 TemporalRanker，
 * 全项目只剩一份归一化规则）。
 */
public final class ToolUtil {

    static final ObjectMapper JSON = JsonMapper.builder().build();

    /** HttpClient 默认不走系统代理，127.0.0.1 不会被送进代理导致 502（Python 版踩过的坑） */
    static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private ToolUtil() {
    }

    // ---------------------------------------------------------------- HTTP

    static JsonNode post(String url, Object payload, String token, int timeoutSec) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(timeoutSec))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            JSON.writeValueAsString(payload), StandardCharsets.UTF_8));
            if (token != null) {
                builder.header("Authorization", "Bearer " + token);
            }
            HttpResponse<String> response = HTTP.send(
                    builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 300) {
                throw new RuntimeException("HTTP " + response.statusCode() + " from " + url);
            }
            return JSON.readTree(response.body());
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    static JsonNode post(String url, Object payload, String token) {
        return post(url, payload, token, 240);
    }

    // ---------------------------------------------------------------- 参数

    /** 极简参数解析：--key value 与 --flag（布尔开关，值为 "true"） */
    static Map<String, String> args(String[] argv) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < argv.length; i++) {
            String arg = argv[i];
            if (arg.startsWith("--")) {
                if (i + 1 < argv.length && !argv[i + 1].startsWith("--")) {
                    map.put(arg.substring(2), argv[++i]);
                } else {
                    map.put(arg.substring(2), "true");
                }
            }
        }
        return map;
    }

    // ---------------------------------------------------------------- gold 文件

    static List<ObjectNode> loadGold(String path) throws IOException {
        List<ObjectNode> rows = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(path), StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            rows.add((ObjectNode) JSON.readTree(line));
        }
        return rows;
    }

    static void writeJson(Path path, JsonNode node) throws IOException {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        Files.writeString(path,
                JSON.writerWithDefaultPrettyPrinter().writeValueAsString(node) + "\n",
                StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------- 同族标题

    static int lcs(String a, String b) {
        int[] prev = new int[b.length() + 1];
        char[] left = a.toCharArray();
        char[] right = b.toCharArray();
        for (int i = 1; i <= left.length; i++) {
            int[] curr = new int[b.length() + 1];
            for (int j = 1; j <= right.length; j++) {
                curr[j] = left[i - 1] == right[j - 1]
                        ? prev[j - 1] + 1
                        : Math.max(prev[j], curr[j - 1]);
            }
            prev = curr;
        }
        return prev[b.length()];
    }

    /**
     * 两个标题是否属于同一族：同一份通知的不同年份版本 / 抓取副本。
     * 阈值 0.8 与 TemporalRanker.FAMILY_SIMILARITY 一致——评测判定和检索侧收敛
     * 必须用同一把尺子，否则「检索认为同族折叠了、评测却判 MISS」的对不上没法排查。
     */
    static boolean sameFamily(String a, String b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        return (double) lcs(a, b) / Math.min(a.length(), b.length()) >= 0.8;
    }

    // ---------------------------------------------------------------- JDBC

    static Connection db() throws SQLException {
        return DriverManager.getConnection(
                "jdbc:postgresql://localhost:5432/student_rag", "postgres", "postgres");
    }

    // ---------------------------------------------------------------- 小件

    /** 在数组里找第一个满足条件的元素下标（0 起），找不到返回 -1 */
    static int firstIndex(ArrayNode array, java.util.function.Predicate<JsonNode> test) {
        for (int i = 0; i < array.size(); i++) {
            if (test.test(array.get(i))) {
                return i;
            }
        }
        return -1;
    }

    static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    static int intOr(JsonNode node, String field, int fallback) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? fallback : value.asInt();
    }
}
