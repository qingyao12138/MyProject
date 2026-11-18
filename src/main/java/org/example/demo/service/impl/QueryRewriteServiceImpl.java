package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.service.ModelGateway;
import org.example.demo.config.RagProperties;
import org.example.demo.entity.ChatHistory;
import org.example.demo.service.QueryRewriteService;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 基于小模型的查询改写。
 * <p>
 * 三类改写合并在一次调用里完成，避免多次往返把延迟叠起来：
 * <ol>
 *   <li><b>历史独立化</b>：把「那要带什么材料」还原成「补办学生证需要带什么材料」；</li>
 *   <li><b>措辞归一</b>：把口语换成公文措辞（饭卡 → 校园一卡通），贴近文档用词；</li>
 *   <li><b>多路变体</b>：同一意思换几种说法，分别召回后取并集，弥补单句向量的偏向。</li>
 * </ol>
 * 超时是硬约束：改写只是为了救回本该拒答的问题，绝不能因为它把一次正常问答拖慢，
 * 所以用独立线程 + {@code Future#get(timeout)}，超时直接放弃并沿用首轮结果。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueryRewriteServiceImpl implements QueryRewriteService {

    /**
     * 输出行的编号前缀，模型经常无视「不要编号」的要求
     */
    private static final Pattern LEADING_NOISE = Pattern.compile("^[\\s\\-*•·\\d]+[.、)）:：]?\\s*");

    /**
     * 包裹用的引号与书名号
     */
    private static final Pattern WRAPPING = Pattern.compile("^[\\s\"'“”‘’《》]+|[\\s\"'“”‘’《》]+$");

    /**
     * 单条改写语句的字数上限，过长会重新引入无关信息
     */
    private static final int MAX_QUERY_LENGTH = 40;

    /**
     * 送给模型的历史轮数，两轮足够消解指代，再多只会让模型跑题
     */
    private static final int HISTORY_FOR_REWRITE = 2;

    private final ModelGateway modelGateway;

    private final RagProperties properties;

    // 虚拟线程而不是单线程执行器：调用方 future.get(4s) 超时后 cancel(true)，
    // 但 HttpURLConnection 的阻塞读不响应中断，单线程执行器的唯一 worker 会被
    // 挂起任务堵死、后续任务全部排队。虚拟线程一任务一线程，挂起只占自己。
    private final ExecutorService worker =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("query-rewrite-", 0).factory());

    @Override
    public List<String> variants(String question, List<ChatHistory> priorTurns) {
        RagProperties.Rewrite config = properties.getRewrite();
        if (!config.isEnabled() || question == null || question.isBlank()) {
            return List.of();
        }
        // 降级期间不跑改写：这条路是"救一个即将拒答的问题"，用本地 7B 改出来的变体
        // 常常只是把原问句换个说法（甚至改错主语），召回质量提升有限却要多等几秒
        if (modelGateway.degraded()) {
            log.info("云端模型降级中，跳过查询改写");
            return List.of();
        }

        Future<List<String>> future = worker.submit(() -> rewrite(question, priorTurns, config.getVariants()));
        try {
            List<String> result = future.get(config.getTimeoutMs(), TimeUnit.MILLISECONDS);
            if (!result.isEmpty()) {
                log.debug("查询改写：{} → {}", question, result);
            }
            return result;
        } catch (Exception e) {
            // 超时不取消任务会一直占着 ollama 的并发槽位，后面的请求排队更久
            future.cancel(true);
            log.warn("查询改写跳过（{}），沿用首轮检索结果", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private List<String> rewrite(String question, List<ChatHistory> priorTurns, int limit) {
        String history = historyBlock(priorTurns);
        String prompt = """
                你是高校知识库的检索语句改写器。学生口语化的提问往往和文档用词对不上，
                直接检索会漏掉正确资料。请把下面的提问改写成更适合检索的说法。

                %s当前提问：%s

                输出要求：
                1. 第 1 行：把当前提问改写成不依赖上下文的完整问题。若提问本身已经完整，原样输出。
                   问句里出现「它」「这个」「那」时，必须换成对话历史里的具体事项。
                2. 第 2 行起：再给 %d 条意思相同但措辞不同的问法。
                   只允许补充同义说法，不允许替换原问句里的名词和动词。
                   口语简称可以展开（饭卡→校园一卡通），但展开后必须仍是学校文档里实际在用的叫法。
                   不要为了「更正式」把现成的词换掉：「消磁」在校园卡场景里本来就是文档用词，
                   改写成「磁化异常」这种文档里从没出现过的说法，会把检索带偏到完全无关的材料。
                3. 每行只写一条查询，不超过 %d 字，不要编号、不要解释、不要引号、不要重复。
                4. 只输出查询行，不要输出任何别的内容。
                """.formatted(history, question, Math.max(limit - 1, 1), MAX_QUERY_LENGTH);

        String text = modelGateway.callFast(new Prompt(prompt), "查询改写");
        return parse(text, question, limit);
    }

    private String historyBlock(List<ChatHistory> priorTurns) {
        if (priorTurns == null || priorTurns.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder("对话历史：\n");
        priorTurns.stream()
                .skip(Math.max(0, priorTurns.size() - HISTORY_FOR_REWRITE))
                .forEach(turn -> {
                    if (turn.getQuestion() != null) {
                        builder.append("学生：").append(turn.getQuestion()).append('\n');
                    }
                    if (turn.getAnswer() != null) {
                        builder.append("助手：")
                                .append(turn.getAnswer().length() > 120
                                        ? turn.getAnswer().substring(0, 120) + "…"
                                        : turn.getAnswer())
                                .append('\n');
                    }
                });
        return builder.toString();
    }

    /**
     * 清洗模型输出：去编号、去引号、滤掉过短和重复的行，并剔除与原始问题完全相同的句子
     * （同句不带来新的召回视角，白白多算一次向量）。
     */
    private List<String> parse(String text, String question, int limit) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : text.split("\\R")) {
            String line = WRAPPING.matcher(LEADING_NOISE.matcher(raw).replaceAll("")).replaceAll("");
            if (line.length() < 4 || line.length() > MAX_QUERY_LENGTH * 2) {
                continue;
            }
            if (question != null && line.contains(question.trim()) && line.length() <= question.trim().length() + 2) {
                continue;
            }
            if (line.endsWith("：") || line.endsWith(":")) {
                continue;
            }
            if (seen.add(line) && seen.size() >= limit) {
                break;
            }
        }
        return new ArrayList<>(seen.stream().filter(Objects::nonNull).toList());
    }
}
