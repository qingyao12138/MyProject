package org.example.demo.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.example.demo.service.ModelGateway;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 对话模型网关：默认<b>本地优先</b>，需要时可切回「云端主力 + 本地兜底」。
 * <p>
 * 两种模式由 {@code rag.model.local-first} 决定：
 * <ul>
 *   <li><b>本地优先（当前）</b>：直接走 {@link LocalOllamaClient}，云端一行代码都不碰。
 *       答辩 / 演示 / 断网环境用这个——稳定、零费用、可离线，而且能控制 think 开关。</li>
 *   <li><b>云端优先</b>：走下面的三条容错设计，云端挂了自动降级。</li>
 * </ul>
 * <p>
 * 云端优先模式下的三个关键设计：
 * <ol>
 *   <li><b>熔断</b>：云端连续失败 {@code failure-threshold} 次后，接下来 {@code cooldown-ms}
 *       内直接走本地，不再尝试云端。理由是 429 不是偶发抖动——它有重试开销（Spring AI 重试
 *       一次约 3.7 秒），不熔断的话<b>每个问题都要先白白等几秒</b>，演示时像卡死。</li>
 *   <li><b>超时</b>：同步调用包一层 {@code Future#get(timeout)}。云端既会"快速报错"也会
 *       "连接挂住不回"，后者不设超时就是无限等待。</li>
 *   <li><b>流式的两种失败</b>：一个字都没吐时整段换本地；已经吐了半句时<b>保留半句并正常收尾</b>，
 *       因为此时再追加一段完整答案会让用户看到"两段拼接"的文字。</li>
 * </ol>
 * 本地客户端由 Spring 注入单例，不再懒加载。
 */
@Slf4j
@Service
public class ModelGatewayImpl implements ModelGateway {

    /**
     * 备胎调用跑在虚拟线程上：{@code Future#get(timeout)} 需要一个可中断的执行体，
     * 而虚拟线程的创建开销低到可以"每次调用新建一个"
     */
    private final ExecutorService worker = Executors.newVirtualThreadPerTaskExecutor();

    private final ChatModel primary;

    private final RagProperties properties;

    private final AtomicInteger consecutiveFailures = new AtomicInteger();

    /**
     * 熔断截止时间戳；当前时间小于它就跳过云端
     */
    private volatile long skipPrimaryUntil = 0L;

    private volatile String lastFailure = "";

    /**
     * 最近一次"真的走了本地"的时间戳。
     * <p>
     * 只靠熔断状态判断"当前是否降级"是不够的：第一次失败时熔断还没开（阈值 2），
     * 这一轮的回答已经是本地生成的了。用一个时间窗把这种边界情况也覆盖住——
     * 谁都不希望本地兜底的答案被当成正常答案缓存 30 分钟。
     */
    private volatile long lastFallbackAt = 0L;

    private final LocalOllamaClient localClient;

    /**
     * 主模型本身就是 Ollama（{@code spring.ai.model.chat=ollama}，即纯本地模式）时，
     * 再兜底只会 new 出一个一模一样的模型，没有意义。这种情况直接透传
     */
    private final boolean primaryIsLocal;

    public ModelGatewayImpl(ChatModel chatModel, RagProperties properties,
                            LocalOllamaClient localClient) {
        this.primary = chatModel;
        this.properties = properties;
        this.localClient = localClient;
        this.primaryIsLocal = chatModel instanceof OllamaChatModel;
        if (properties.getModel().isLocalFirst()) {
            log.info("对话模型：本地优先（{}），云端不参与；思考档位={}",
                    properties.getModel().getFallbackModel(),
                    properties.getModel().isThink() ? properties.getModel().getThinkLevel() : "off");
        } else if (primaryIsLocal) {
            log.info("当前对话模型为本地 Ollama，云端兜底不启用");
        }
    }

    @Override
    public String call(Prompt prompt, String tag) {
        return call(prompt, tag, null);
    }

    /**
     * @param thinkLevel 本轮思考档位，{@code null} 表示沿用配置。只对本地路径有意义
     */
    @Override
    public String call(Prompt prompt, String tag, String thinkLevel) {
        RagProperties.Model config = properties.getModel();
        // 【本地优先】云端整个从链路上摘掉，连一次失败尝试都不做。
        // 开关见 rag.model.local-first；要回云端优先把它改回 false 即可，下面的云端链路原样还在。
        if (config.isLocalFirst()) {
            return localClient.call(prompt, config, thinkLevel);
        }
        if (primaryIsLocal || !config.isFallbackEnabled()) {
            return localClient.call(prompt, config, thinkLevel);
        }
        if (melting()) {
            log.info("[{}] 云端熔断中（剩余 {}s），直接用本地 {}",
                    tag, remainingSeconds(), config.getFallbackModel());
            return localClient.call(prompt, config, thinkLevel);
        }

        long start = System.currentTimeMillis();
        try {
            String text = callPrimaryWithTimeout(prompt, config);
            recover(tag);
            return text;
        } catch (Exception e) {
            lastFailure = brief(e);
            int failures = consecutiveFailures.incrementAndGet();
            if (failures >= config.getFailureThreshold()) {
                openBreaker(config);
            }
            lastFallbackAt = System.currentTimeMillis();
            log.warn("[{}] 云端模型失败（{}ms，连续第 {} 次）：{} —— 本轮改用本地 {}",
                    tag, System.currentTimeMillis() - start, failures, lastFailure,
                    config.getFallbackModel());
            return localClient.call(prompt, config, thinkLevel);
        }
    }

    /**
     * 辅助调用：本地分支强制不思考，云端分支与 {@link #call} 一致。
     * <p>
     * 只在<b>本地优先</b>与<b>本地兜底</b>两条本地路径上生效；云端模式下思考由
     * {@code reasoning-effort} 控制，这里不干预。
     */
    @Override
    public String callFast(Prompt prompt, String tag) {
        RagProperties.Model config = properties.getModel();
        if (config.isLocalFirst() || primaryIsLocal || !config.isFallbackEnabled() || melting()) {
            return localClient.call(prompt, config, "off");
        }
        return call(prompt, tag);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt, String tag) {
        return stream(prompt, tag, null);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt, String tag, String thinkLevel) {
        RagProperties.Model config = properties.getModel();
        // 【本地优先】同 call()：不碰云端
        if (config.isLocalFirst()) {
            return localClient.stream(prompt, config, thinkLevel);
        }
        if (primaryIsLocal || !config.isFallbackEnabled()) {
            return localClient.stream(prompt, config, thinkLevel);
        }
        if (melting()) {
            log.info("[{}] 云端熔断中（剩余 {}s），流式走本地 {}", tag, remainingSeconds(),
                    config.getFallbackModel());
            return localClient.stream(prompt, config, thinkLevel);
        }

        AtomicBoolean emitted = new AtomicBoolean(false);
        return primary.stream(prompt)
                .doOnNext(response -> {
                    String text = textOf(response);
                    if (text != null && !text.isEmpty()) {
                        emitted.set(true);
                    }
                })
                .doOnComplete(() -> recover(tag))
                .onErrorResume(e -> {
                    lastFailure = brief(e);
                    int failures = consecutiveFailures.incrementAndGet();
                    if (failures >= config.getFailureThreshold()) {
                        openBreaker(config);
                    }
                    if (emitted.get()) {
                        log.warn("[{}] 云端流式生成中途失败（连续第 {} 次）：{} —— 保留已输出内容",
                                tag, failures, lastFailure);
                        return Flux.empty();
                    }
                    lastFallbackAt = System.currentTimeMillis();
                    log.warn("[{}] 云端流式不可用（连续第 {} 次）：{} —— 整段改用本地 {}",
                            tag, failures, lastFailure, config.getFallbackModel());
                    return localClient.stream(prompt, config, thinkLevel);
                });
    }

    @Override
    public boolean degraded() {
        // 本地优先属于"配置选定的模式"，不是故障降级：答案照样正常落库、正常缓存
        if (properties.getModel().isLocalFirst()) {
            return false;
        }
        // 熔断中，或者刚刚真的降级过（第一次失败时熔断还没开）
        return melting() || System.currentTimeMillis() - lastFallbackAt < properties.getModel().getCooldownMs();
    }

    @Override
    public Map<String, Object> stats() {
        RagProperties.Model config = properties.getModel();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("localFirst", config.isLocalFirst());
        data.put("think", config.isThink() ? config.getThinkLevel() : "off");
        data.put("fallbackEnabled", config.isFallbackEnabled());
        data.put("fallbackModel", config.getFallbackModel());
        data.put("degraded", melting());
        data.put("consecutiveFailures", consecutiveFailures.get());
        data.put("cooldownRemainingMs", Math.max(0, skipPrimaryUntil - System.currentTimeMillis()));
        data.put("lastFailure", lastFailure);
        return data;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private String callPrimaryWithTimeout(Prompt prompt, RagProperties.Model config) throws Exception {
        long timeout = config.getCallTimeoutMs();
        Future<String> future = worker.submit(() -> textOf(primary.call(prompt)));
        try {
            return future.get(timeout, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            throw new IllegalStateException("超过 " + timeout + "ms 未返回", e);
        }
    }

    /**
     * 成功一次就清零：云端恢复后应该立刻回到主力，而不是等冷却期走完
     */
    private void recover(String tag) {
        if (consecutiveFailures.getAndSet(0) > 0) {
            log.info("[{}] 云端模型已恢复，退出本地兜底", tag);
        }
        skipPrimaryUntil = 0L;
    }

    private void openBreaker(RagProperties.Model config) {
        skipPrimaryUntil = System.currentTimeMillis() + config.getCooldownMs();
        log.warn("云端模型连续失败达 {} 次，熔断 {} 秒：期间全部走本地 {}",
                config.getFailureThreshold(), config.getCooldownMs() / 1000, config.getFallbackModel());
    }

    private boolean melting() {
        return System.currentTimeMillis() < skipPrimaryUntil;
    }

    private long remainingSeconds() {
        return Math.max(0, (skipPrimaryUntil - System.currentTimeMillis()) / 1000);
    }

    private static String textOf(ChatResponse response) {
        if (response == null || response.getResult() == null
                || response.getResult().getOutput() == null) {
            return "";
        }
        String text = response.getResult().getOutput().getText();
        return text == null ? "" : text;
    }

    /**
     * 云端的错误消息常常是整段 JSON（429 的 body 有两三百字），日志里留前 200 字够定位问题，
     * 再多只会把同一次故障的其他日志顶出屏幕
     */
    private static String brief(Throwable e) {
        Throwable cursor = e;
        while (cursor.getCause() != null && cursor.getCause() != cursor) {
            cursor = cursor.getCause();
        }
        String message = cursor.getMessage() == null ? cursor.getClass().getSimpleName()
                : cursor.getClass().getSimpleName() + ": " + cursor.getMessage();
        message = message.replaceAll("\\s+", " ");
        return message.length() > 200 ? message.substring(0, 200) + "…" : message;
    }
}
