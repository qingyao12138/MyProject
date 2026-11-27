package org.example.demo.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 「数据库接入」相关配置。
 *
 * <p>接入链路：RAG 后端把连接参数转给本机的 JSON 导出器，导出器读源库、每张表落一个 JSON，
 * RAG 再把 JSON 拉回来转成文本、切块、向量化，写进 documents / document_chunks。
 * 导出器是独立进程，地址与共享令牌都在这里配。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "rag.integration")
public class IntegrationProperties {

    /** 导出器地址。RAG 跑在容器里、导出器跑在宿主机时用 host.docker.internal */
    private String exporterBaseUrl = "http://host.docker.internal:8099";

    /** 与导出器约定的共享令牌（导出器的 exporter.api-token），留空表示导出器未开鉴权 */
    private String apiToken = "";

    /** 连接导出器的超时（毫秒） */
    private int connectTimeoutMs = 5000;

    /** 读导出器响应的超时（毫秒） */
    private int readTimeoutMs = 60000;

    /** 导出任务最长等待时间（秒），超时按失败处理 */
    private int exportTimeoutSeconds = 900;

    /** 轮询导出状态的间隔（毫秒） */
    private int pollIntervalMs = 1000;

    /** 单个分块的目标字数，超过就按分号切段 */
    private int chunkChars = 600;

    /** 一次送进嵌入模型的分块数 */
    private int embedBatch = 16;

    /** documents.source 前缀，最终写成「前缀:表名」，也是幂等替换的依据 */
    private String sourcePrefix = "数据库接入";
}
