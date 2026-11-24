package org.example.demo.service.impl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 直接走 HTTP 调 Ollama 的 /api/chat。
 * <p>
 * 为什么不复用 Spring AI 的 {@code OllamaChatModel}：Spring AI（1.0 与 2.0 皆然）的
 * {@code OllamaOptions} 里<b>没有 think 字段</b>，而 Qwen3.5 的思考模式必须靠请求体的
 * 顶层 {@code "think"} 开关（ollama 按模型架构元数据判断"这是思考模型"，
 * 默认 think=true，改 chat template 也拦不住 —— 实测模板里只要出现 &lt;think&gt;，
 * ollama 就按自己的规则重写生成提示）。
 * <p>
 * 不关思考的代价：RAG 的每道题先空转 200~300 token 思考，7~15 秒后才开始出字。
 * 关掉后首字约 2 秒，答案在"资料一句话能答"的题上无差别；但计数、名额筛选这类
 * 需要先把候选逐个过一遍的题，开着思考更稳（实测公寓楼栋数 7B 关思考答 13 栋且自相矛盾，
 * 9B 开思考按编号列出后给出正确的 20 栋）。所以做成了配置项 {@code rag.model.think-level}。
 * <p>
 * 顺带还拿到两个原来拿不到的控制项：{@code keep_alive}（避免 9B 反复装卸）
 * 和精确的采样参数（Qwen3.5 思考 / 非思考两套官方推荐值）。
 */
@Slf4j
@Component
public class LocalOllamaClient {

    /**
     * 思考片段的标记，写在 {@code AssistantMessage} 的 properties 里。
     * <p>
     * 上层据此把 {@code message.thinking} 与 {@code message.content} 分开：
     * 思考内容不能进答案（否则用户会看到"好的，让我先想想……"），
     * 但也不能直接丢掉 —— 流式时正文要等思考结束才出现，中间那 7 秒前端会以为卡死，
     * 把它作为独立的 SSE 事件推出去，界面能显示"正在思考"。
     */
    public static final String THINKING_FLAG = "thinking";

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    /**
     * 同步调用，思考档位取配置（主回答走这条）。返回模型输出的正文（不含思考过程）。
     */
    public String call(Prompt prompt, RagProperties.Model config) {
        return call(prompt, config, config.getThinkLevel());
    }

    /**
     * 同步调用，显式指定思考档位（{@code off}/{@code low}/{@code medium}/{@code high}，
     * 空值回落到配置）。
     * <p>
     * 为什么需要这个重载：本地优先后，<b>所有</b> LLM 调用都落到同一个 9B 上——
     * HyDE、查询改写、记忆抽取、文档摘要都算。这些辅助调用本来就有 6 秒级的超时预算，
     * 让它们也先思考 20 秒等于整条链路必然超时；而 ollama 对同一模型是排队处理的，
     * 辅助调用占着不放，主回答也得跟着排队。所以只有主回答按档位思考，其余一律 {@code off}。
     * <p>
     * 另一个来源是前端每轮传来的开关（{@code ChatRequest#thinkLevel}），
     * 演示时可以在"关掉、5 秒出答案"和"开低档、想清楚再答"之间现场切换。
     */
    public String call(Prompt prompt, RagProperties.Model config, String thinkLevel) {
        String level = normalize(config, thinkLevel);
        try {
            return callOnce(prompt, config, level);
        } catch (ThinkStalledException e) {
            // 思考把整轮预算耗光（正文一个字没剩下，或者撞到 thinkTimeoutMs），这一轮思考是纯亏：
            // 实测同一道熄灯时间题，low 档跑了 192 秒、思考 19464 字、正文 0 字最后报错，
            // 而同一题关掉思考 8.7 秒就答对了。所以不让用户看到失败页，直接关思考重答一次。
            // 这类"想太久"的题几乎都是资料里没有确切依据，关掉思考反而会老实说"未提及"
            log.warn("思考未产出可用正文，自动关闭思考重试一次：{}", e.getMessage());
            try {
                String answer = callOnce(prompt, config, "off");
                log.info("关闭思考重试成功，本轮实际按 off 档作答");
                return answer;
            } catch (Exception again) {
                throw new IllegalStateException("本地模型调用失败（已关闭思考重试过一次）："
                        + again.getMessage(), again);
            }
        } catch (Exception e) {
            throw new IllegalStateException("本地模型调用失败：" + e.getMessage(), e);
        }
    }

    /**
     * 单次调用。失败抛原始异常，由 {@link #call(Prompt, RagProperties.Model, String)} 决定
     * 要不要关掉思考重试——单次调用只负责如实报告发生了什么，不掺重试策略。
     */
    private String callOnce(Prompt prompt, RagProperties.Model config, String level) throws Exception {
        boolean think = isThinking(level);
        try {
            HttpURLConnection connection = open(config, false, think);
            byte[] body = objectMapper.writeValueAsBytes(payload(prompt, config, false, level));
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new IllegalStateException("Ollama HTTP " + status + "：" + errorOf(connection));
            }
            try (InputStream in = connection.getInputStream()) {
                JsonNode root = objectMapper.readTree(in);
                String content = root.path("message").path("content").asText("");
                String thinking = root.path("message").path("thinking").asText("");
                // 把 ollama 的计时原样记下来：prompt_eval 是"读提示词"的耗时，eval 是"写字"的耗时。
                // 思考模式下这两项会拉开一个数量级，没有这行数据就只能靠猜瓶颈在检索还是在模型
                long ms = root.path("total_duration").asLong(0) / 1_000_000;
                log.info("本地模型返回（think={}）：提示词 {} token / 思考 {} 字 / 正文 {} 字，{}ms",
                        level,
                        root.path("prompt_eval_count").asInt(0), thinking.length(), content.length(), ms);
                if (content.isBlank()) {
                    // 只思考没正文：几乎都是上下文被思考吃光（num_ctx 太小）。
                    // 绝对不能把思考内容当答案交出去——那是"用户问的是……我需要查看资料"
                    // 这种推理草稿，用户看到会以为系统坏了。如实报错，让上层走统一的失败提示。
                    log.warn("本地模型只有思考、没有正文（think={}，num_ctx={}，思考 {} 字）：{}",
                            level,
                            think ? Math.max(config.getFallbackNumCtx(), config.getThinkNumCtx())
                                    : config.getFallbackNumCtx(),
                            thinking.length(),
                            thinking.length() > 120 ? thinking.substring(0, 120) + "…" : thinking);
                    throw new ThinkStalledException(think
                            ? "思考 " + thinking.length() + " 字后正文为空（think=" + level + "）"
                            : "正文为空（think=" + level + "）");
                }
                return content;
            }
        } catch (SocketTimeoutException e) {
            // 思考跑飞了撞到 thinkTimeoutMs。没开思考的超时属于真的调用不通，
            // 重试也不会好，照常往上抛
            if (think) {
                throw new ThinkStalledException("思考超过 " + config.getThinkTimeoutMs()
                        + "ms 仍未收敛（think=" + level + "）");
            }
            throw e;
        }
    }

    /**
     * 「思考跑了但没留下正文」。单独一个类型是为了和真正的调用故障区分开：
     * 调用故障重试也没用，而这种情况关掉思考重试大概率能成
     */
    private static class ThinkStalledException extends RuntimeException {
        ThinkStalledException(String message) {
            super(message);
        }
    }

    /**
     * 流式调用。Ollama 用 NDJSON（每行一个 JSON 对象），不是 SSE，
     * 所以按行读、逐个解析，遇到 {@code done:true} 收尾。
     * <p>
     * 读 socket 是阻塞操作，放在 boundedElastic 上，避免占住 Netty 的事件循环线程。
     */
    public Flux<ChatResponse> stream(Prompt prompt, RagProperties.Model config) {
        return stream(prompt, config, config.getThinkLevel());
    }

    /**
     * 流式调用，显式指定思考档位
     */
    public Flux<ChatResponse> stream(Prompt prompt, RagProperties.Model config, String thinkLevel) {
        String level = normalize(config, thinkLevel);
        boolean think = isThinking(level);
        return Flux.<ChatResponse>create(sink -> {
            HttpURLConnection connection = null;
            try {
                connection = open(config, true, think);
                byte[] body = objectMapper.writeValueAsBytes(payload(prompt, config, true, level));
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body);
                }
                int status = connection.getResponseCode();
                if (status != 200) {
                    sink.error(new IllegalStateException("Ollama HTTP " + status + "：" + errorOf(connection)));
                    return;
                }
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    boolean bodyStarted = false;
                    while ((line = reader.readLine()) != null) {
                        if (line.isBlank()) {
                            continue;
                        }
                        JsonNode node = objectMapper.readTree(line);
                        if (node.path("done").asBoolean(false)) {
                            break;
                        }
                        // 开思考时，正文之前会有一段 thinking 增量。两者共用同一个 sink，
                        // 靠 metadata 区分：上层把 content 拼进答案，thinking 只做提示
                        String thought = node.path("message").path("thinking").asText("");
                        if (!thought.isEmpty()) {
                            sink.next(wrap(thought, true));
                        }
                        String piece = node.path("message").path("content").asText("");
                        if (!piece.isEmpty()) {
                            bodyStarted = true;
                            sink.next(wrap(piece, false));
                        }
                    }
                    // 一直思考、正文一个字都没出：用户已经盯着"正在推理"看了几分钟，
                    // 这时候回一个空答案等于白等。关掉思考同步补一次，把结果当成
                    // 最后一段正文补发出去——上层只会看到"来了一段较长的正文"，无需改协议
                    if (think && !bodyStarted) {
                        log.warn("流式思考未产出正文，改用关闭思考补答一次");
                        String rescue = call(prompt, config, "off");
                        sink.next(wrap(rescue, false));
                    }
                    sink.complete();
                }
            } catch (Exception e) {
                sink.error(e);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // ------------------------------------------------------------------

    /**
     * 档位归一化：空值回落到配置值，其余统一成小写。
     * <p>
     * 合法值的白名单校验在 Controller（因为要拦住从请求体透传进 Ollama 的任意字符串），
     * 这里只做兜底，防止某个内部调用忘了传。
     */
    static String normalize(RagProperties.Model config, String thinkLevel) {
        if (thinkLevel == null || thinkLevel.isBlank()) {
            String fallback = config.getThinkLevel();
            return fallback == null || fallback.isBlank() ? "off" : fallback.trim().toLowerCase();
        }
        return thinkLevel.trim().toLowerCase();
    }

    /**
     * 这个档位算不算"要思考"
     */
    public static boolean isThinking(String thinkLevel) {
        return thinkLevel != null && !thinkLevel.isBlank() && !"off".equalsIgnoreCase(thinkLevel.trim());
    }

    private static ChatResponse wrap(String text, boolean thinking) {
        // Spring AI 2.0：双参构造器已移除，公共构造路径改用 builder（thinking 标记
        // 仍走 message properties，上层 stream 据此把思考片段与正文分开）
        Map<String, Object> metadata = thinking ? Map.of(THINKING_FLAG, true) : Map.of();
        AssistantMessage message = AssistantMessage.builder()
                .content(text)
                .properties(metadata)
                .build();
        return new ChatResponse(List.of(new Generation(message)));
    }

    /**
     * 某条流式响应是不是思考片段。上层用它决定"进答案"还是"只做进度提示"
     */
    public static boolean isThinking(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return false;
        }
        Object flag = response.getResult().getOutput().getMetadata().get(THINKING_FLAG);
        return Boolean.TRUE.equals(flag);
    }

    private HttpURLConnection open(RagProperties.Model config, boolean stream, boolean think) throws Exception {
        String url = trimTrailingSlash(config.getFallbackBaseUrl()) + "/api/chat";
        HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setConnectTimeout(10_000);
        long budget = think ? config.getThinkTimeoutMs() : config.getCallTimeoutMs();
        connection.setReadTimeout((int) Math.min(budget, Integer.MAX_VALUE));
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (stream) {
            connection.setRequestProperty("Accept", "application/x-ndjson");
        }
        return connection;
    }

    private Map<String, Object> payload(Prompt prompt, RagProperties.Model config,
                                        boolean stream, String thinkLevel) {
        boolean think = isThinking(thinkLevel);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.getFallbackModel());
        body.put("messages", messages(prompt));
        body.put("stream", stream);
        // 关键：由调用方决定开/关思考，见类注释与 call(prompt, config, thinkLevel)。
        // 传档位字符串（low/medium/high）而不是 true：ollama 0.40 起支持档位，
        // 不带档位的 true 等于 high 且不封顶，实测同一题能从 14 秒涨到 60 秒
        body.put("think", think ? thinkLevel : Boolean.FALSE);
        // 9B 模型重新装载要好几秒，默认 5 分钟太短，演示间隔稍长就得重载
        body.put("keep_alive", "30m");

        Map<String, Object> options = new LinkedHashMap<>();
        // 开思考时必须放大上下文：思考 + 正文共用 num_ctx 预算，4096 会被思考吃光，
        // 结果只有推理草稿、没有答案（理由见 RagProperties.Model#thinkNumCtx）
        options.put("num_ctx", think
                ? Math.max(config.getFallbackNumCtx(), config.getThinkNumCtx())
                : config.getFallbackNumCtx());
        if (think) {
            // Qwen3 系列官方推荐的"思考模式"取值：温度偏低、top_p 放宽，
            // 让它能在多条候选路径上把条件逐个核一遍，而不是早早收敛到一个数
            options.put("temperature", 0.6);
            options.put("top_p", 0.95);
            options.put("top_k", 20);
        } else {
            // 非思考模式官方推荐值。RAG 的答案由检索到的资料约束，
            // 需要的是"照抄资料"的稳定性，所以 top_p 收得更紧
            options.put("temperature", 0.7);
            options.put("top_p", 0.8);
            options.put("top_k", 20);
        }
        options.put("repeat_penalty", 1.05);
        body.put("options", options);
        return body;
    }

    private List<Map<String, Object>> messages(Prompt prompt) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Message message : prompt.getInstructions()) {
            String role = switch (message.getMessageType()) {
                case SYSTEM -> "system";
                case ASSISTANT -> "assistant";
                default -> "user";
            };
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", role);
            item.put("content", message.getText() == null ? "" : message.getText());
            list.add(item);
        }
        return list;
    }

    private String errorOf(HttpURLConnection connection) {
        try (InputStream error = connection.getErrorStream()) {
            if (error == null) {
                return "";
            }
            String text = new String(error.readAllBytes(), StandardCharsets.UTF_8);
            return text.length() > 200 ? text.substring(0, 200) + "…" : text;
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String trimTrailingSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
