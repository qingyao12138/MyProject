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

/**
 * 扫描件 OCR 服务的客户端。
 * <p>
 * 只在上传链路的兜底分支里被调用：Tika 抽出来的正文明显过短时，把原始字节转过去
 * 做一次 OCR。服务挂掉或超时不影响上传——退回到 Tika 的结果，并在日志里明确告警，
 * 因为「入库了但内容是空的」比「上传失败」更难发现。
 * <p>
 * 失败后熔断 30 秒，和重排服务同样的策略：OCR 一次要几十秒，不能让它把上传接口拖死。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OcrClient {

    /**
     * 熔断时长：失败后这段时间内直接跳过 OCR
     */
    private static final long CIRCUIT_OPEN_MS = 30_000L;

    private final RagProperties properties;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(3000))
            .build();

    private volatile long circuitOpenUntil = 0L;

    /**
     * 当前是否可以调用 OCR 服务
     */
    public boolean isAvailable() {
        return properties.getOcr().isEnabled() && System.currentTimeMillis() > circuitOpenUntil;
    }

    /**
     * 对扫描件做 OCR。
     *
     * @param data 文件原始字节（PDF 或图片）
     * @return 识别出的正文；不可用、失败或识别结果为空时返回 null
     */
    public String recognize(byte[] data) {
        if (!isAvailable() || data == null || data.length == 0) {
            return null;
        }
        RagProperties.Ocr config = properties.getOcr();

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(config.getUrl()))
                    .timeout(Duration.ofMillis(config.getTimeoutMs()))
                    .header("Content-Type", "application/octet-stream")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(data))
                    .build();

            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (response.statusCode() != 200) {
                throw new IllegalStateException("HTTP " + response.statusCode() + " " + response.body());
            }

            JsonNode root = objectMapper.readTree(response.body());
            int pageCount = root.path("page_count").asInt(0);
            boolean truncated = root.path("truncated").asBoolean(false);
            int chars = root.path("chars").asInt(0);
            long cost = root.path("cost_ms").asLong(0);

            StringBuilder text = new StringBuilder(chars + 64);
            for (JsonNode page : root.path("pages")) {
                String pageText = page.path("text").asText("").trim();
                if (!pageText.isEmpty()) {
                    if (text.length() > 0) {
                        // 页间空行，避免上一页末句和下一页首句被切成同一句
                        text.append("\n\n");
                    }
                    text.append(pageText);
                }
            }

            if (truncated) {
                log.warn("扫描件共 {} 页，只识别了前 {} 页（受 OCR_MAX_PAGES 限制）",
                        pageCount, root.path("pages").size());
            }
            log.info("OCR 完成：{} 页，{} 字，耗时 {}ms", pageCount, chars, cost);

            String result = text.toString();
            return result.isEmpty() ? null : result;
        } catch (Exception e) {
            openCircuit();
            log.warn("OCR 服务调用失败，本次保留 Tika 结果（该文档可能没有正文）：{}", e.toString());
            return null;
        }
    }

    private void openCircuit() {
        circuitOpenUntil = System.currentTimeMillis() + CIRCUIT_OPEN_MS;
        log.warn("OCR 服务不可用，{} 秒内不再尝试", CIRCUIT_OPEN_MS / 1000);
    }
}
