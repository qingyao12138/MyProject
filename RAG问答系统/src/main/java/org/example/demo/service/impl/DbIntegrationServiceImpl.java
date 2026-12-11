package org.example.demo.service.impl;

import tools.jackson.databind.JsonNode;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.IntegrationProperties;
import org.example.demo.dto.IntegrationRunRequest;
import org.example.demo.entity.DbIntegrationSetting;
import org.example.demo.mapper.DbIntegrationSettingMapper;
import org.example.demo.service.DbIntegrationService;
import org.example.demo.service.DbJsonImporter;
import org.example.demo.vo.IntegrationStatusVO;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 数据库接入的编排层。
 *
 * <p>它自己不做任何数据库读写，只负责三件事：把连接参数转给本机导出器、
 * 盯着导出任务、把导出的 JSON 交给 {@link DbJsonImporter} 落库。
 * 这样"怎么读业务库"仍然只由导出器一个组件回答。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DbIntegrationServiceImpl implements DbIntegrationService {

    private static final int ROW_ID = 1;
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_INSTANT;

    private final DbIntegrationSettingMapper settingMapper;
    private final DbJsonImporter importer;
    private final IntegrationProperties props;

    /** 一次只允许一个接入任务；页面轮询不会因此排队 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "db-integration");
        thread.setDaemon(true);
        return thread;
    });

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final List<IntegrationStatusVO.TableRow> tables =
            Collections.synchronizedList(new ArrayList<>());

    private volatile String state = "IDLE";
    private volatile String message = "";
    private volatile String startedAt;
    private volatile String finishedAt;
    private volatile int totalTables;
    private volatile int doneTables;
    private volatile long rows;
    private volatile long chunks;
    private volatile String outputDir = "";
    private volatile boolean exporterUp = false;
    private volatile long lastPingAt;

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    @Override
    public IntegrationStatusVO status() {
        pingExporter();
        return snapshot(isEnabled());
    }

    @Override
    public IntegrationStatusVO setEnabled(boolean enabled, long userId) {
        DbIntegrationSetting setting = settingMapper.selectById(ROW_ID);
        if (setting == null) {
            setting = new DbIntegrationSetting();
            setting.setId(ROW_ID);
            setting.setEnabled(enabled);
            setting.setUpdatedBy(userId);
            setting.setUpdatedAt(java.time.LocalDateTime.now());
            settingMapper.insert(setting);
        } else {
            setting.setEnabled(enabled);
            setting.setUpdatedBy(userId);
            setting.setUpdatedAt(java.time.LocalDateTime.now());
            settingMapper.updateById(setting);
        }
        log.info("数据库接入被用户 {} {}了", userId, enabled ? "启用" : "停用");
        message = enabled ? "已启用，可以开始接入" : "已停用，接入接口不再执行";
        return status();
    }

    @Override
    public IntegrationStatusVO start(IntegrationRunRequest request, long userId) {
        if (!isEnabled()) {
            throw new IllegalArgumentException("数据库接入未启用，请先由管理员在上方打开开关");
        }
        if (!running.compareAndSet(false, true)) {
            throw new IllegalArgumentException("已有接入任务在跑，等它结束再试");
        }
        request.validate();
        resetState();
        executor.submit(() -> pipeline(request, userId));
        return snapshot(true);
    }

    /* ---------------- 编排 ---------------- */

    private void pipeline(IntegrationRunRequest request, long userId) {
        try {
            state = "RUNNING";
            message = "正在让导出器读取源库…";
            startedAt = ISO.format(Instant.now());

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("type", request.type());
            body.put("url", request.url());
            body.put("host", request.host());
            body.put("port", request.port());
            body.put("database", request.database());
            body.put("username", request.username());
            body.put("password", request.password());
            body.put("schema", request.schema());

            JsonNode accepted = client(props.getReadTimeoutMs())
                    .post().uri("/api/export")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            log.info("导出请求已提交：{}", accepted);

            awaitExportDone();
            importFiles(userId);

            int failed = (int) tables.stream().filter(t -> "FAILED".equals(t.state())).count();
            state = failed == 0 ? "SUCCESS" : "FAILED";
            message = (failed == 0 ? "接入完成：" : "部分表失败：" + failed + " 张，其余已导入：")
                    + tables.size() + " 张表 / " + rows + " 行 / " + chunks + " 块";
        } catch (Exception e) {
            state = "FAILED";
            message = safeMessage(e);
            log.error("数据库接入失败：{}", e.getMessage(), e);
        } finally {
            finishedAt = ISO.format(Instant.now());
            running.set(false);
        }
    }

    /** 盯着导出器，直到 SUCCESS / FAILED 或超时 */
    private void awaitExportDone() {
        long deadline = System.currentTimeMillis() + props.getExportTimeoutSeconds() * 1000L;
        while (true) {
            JsonNode status = client(10_000).get().uri("/api/export/status")
                    .retrieve().body(JsonNode.class);
            if (status == null) {
                throw new IllegalStateException("导出器没有返回状态");
            }
            String exporterState = status.path("state").asText("IDLE");
            totalTables = status.path("totalTables").asInt(0);
            doneTables = status.path("doneTables").asInt(0);
            rows = status.path("totalRows").asLong(0);
            if ("RUNNING".equals(exporterState)) {
                message = "导出器读取中：" + doneTables + "/" + totalTables + " 张表";
            }
            if ("SUCCESS".equals(exporterState)) {
                message = "导出完成，开始写入知识库…";
                return;
            }
            if ("FAILED".equals(exporterState)) {
                throw new IllegalStateException("导出失败：" + status.path("message").asText(""));
            }
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException(
                        "导出超时（" + props.getExportTimeoutSeconds() + " 秒），请检查源库大小或导出器日志");
            }
            sleep(props.getPollIntervalMs());
        }
    }

    /** 逐个文件下载并导入，进度边跑边更新 */
    private void importFiles(long userId) throws Exception {
        JsonNode list = client(30_000).get().uri("/api/files").retrieve().body(JsonNode.class);
        if (list == null || !list.isArray() || list.isEmpty()) {
            throw new IllegalStateException("导出器输出目录里没有文件");
        }

        List<String> names = new ArrayList<>();
        for (JsonNode item : list) {
            if (item.path("manifest").asBoolean(false)) {
                continue;
            }
            String name = item.path("file").asText("");
            if (name.endsWith(".json")) {
                names.add(name);
            }
        }
        if (names.isEmpty()) {
            throw new IllegalStateException("导出器输出目录里没有表的 JSON");
        }

        totalTables = names.size();
        doneTables = 0;
        rows = 0;
        chunks = 0;
        tables.clear();
        for (String name : names) {
            String table = name.substring(0, name.length() - ".json".length());
            tables.add(new IntegrationStatusVO.TableRow(table, "PENDING", 0, 0, null));
            try {
                byte[] json = client(120_000)
                        .get().uri("/api/files/{name}/download", name)
                        .retrieve().body(byte[].class);
                if (json == null || json.length == 0) {
                    throw new IllegalStateException("下载到的文件为空");
                }
                DbJsonImporter.ImportedTable result = importer.importTable(json, userId);
                rows += result.rows();
                chunks += result.chunks();
                replaceRow(table, new IntegrationStatusVO.TableRow(
                        table, "DONE", result.rows(), result.chunks(), null));
            } catch (Exception e) {
                replaceRow(table, new IntegrationStatusVO.TableRow(
                        table, "FAILED", 0, 0, safeMessage(e)));
                log.warn("表 {} 导入失败：{}", table, e.getMessage());
            }
            doneTables++;
            message = "写入知识库：" + doneTables + "/" + totalTables + " 张表";
        }
    }

    /* ---------------- 导出器通信 ---------------- */

    private RestClient client(int readTimeoutMs) {
        HttpClient http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(props.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(props.getExporterBaseUrl())
                .requestFactory(factory);
        if (StringUtils.hasText(props.getApiToken())) {
            builder.defaultHeader("X-Extractor-Token", props.getApiToken());
        }
        return builder.build();
    }

    /** 探活：5 秒内只探一次，页面 2 秒轮询不会把导出器问穿 */
    private void pingExporter() {
        long now = System.currentTimeMillis();
        if (now - lastPingAt < 5000) {
            return;
        }
        lastPingAt = now;
        try {
            JsonNode health = client(2500).get().uri("/api/health").retrieve().body(JsonNode.class);
            exporterUp = health != null && "UP".equals(health.path("status").asText());
            if (health != null) {
                outputDir = health.path("outputDir").asText("");
            }
        } catch (Exception e) {
            exporterUp = false;
            outputDir = "";
        }
    }

    /* ---------------- 状态工具 ---------------- */

    private boolean isEnabled() {
        DbIntegrationSetting setting = settingMapper.selectById(ROW_ID);
        return setting != null && Boolean.TRUE.equals(setting.getEnabled());
    }

    private void resetState() {
        state = "RUNNING";
        message = "已提交，正在准备…";
        startedAt = null;
        finishedAt = null;
        totalTables = 0;
        doneTables = 0;
        rows = 0;
        chunks = 0;
        tables.clear();
    }

    private void replaceRow(String table, IntegrationStatusVO.TableRow row) {
        synchronized (tables) {
            for (int i = 0; i < tables.size(); i++) {
                if (tables.get(i).table().equals(table)) {
                    tables.set(i, row);
                    return;
                }
            }
            tables.add(row);
        }
    }

    private IntegrationStatusVO snapshot(boolean enabled) {
        List<IntegrationStatusVO.TableRow> copy;
        synchronized (tables) {
            copy = List.copyOf(tables);
        }
        return new IntegrationStatusVO(
                enabled,
                running.get(),
                props.getExporterBaseUrl(),
                exporterUp,
                outputDir,
                state,
                message,
                startedAt,
                finishedAt,
                totalTables,
                doneTables,
                rows,
                chunks,
                copy);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(Math.max(200, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("接入被中断");
        }
    }

    private String safeMessage(Throwable e) {
        String text = e.getMessage();
        if (text == null || text.isBlank()) {
            return "请求失败，请查看后端日志";
        }
        return text.length() > 180 ? text.substring(0, 180) + "…" : text;
    }
}
