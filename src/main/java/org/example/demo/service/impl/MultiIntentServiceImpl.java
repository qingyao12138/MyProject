package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.example.demo.service.MultiIntentService;
import org.example.demo.service.ModelGateway;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 多意图拆解的本地实现。
 * <p>
 * 为什么要做：像「转专业要什么条件，学费怎么算」这种提问，向量只会向两件事的中间地带靠，
 * 召回的资料对两件事都不完整，而模型又天然倾向于答前半句——用户拿到的答案是"对了一半"。
 * 拆成两个子问题分别召回后，两边的资料都能进上下文，模型才能逐条作答。
 * <p>
 * 两道门，先便宜后昂贵：
 * <ol>
 *   <li><b>启发式预筛</b>：没有多个问号、也没有「另外 / 顺便 / 还有」这类并列标记，直接判单意图。
 *       绝大多数提问停在这一步，零额外延迟；</li>
 *   <li><b>小模型判定</b>：通过预筛的才花一次调用，让模型判断是否真的问了多件事并输出子问题。
 *       模型说单意图就照单意图处理——预筛允许误报，判定不允许。</li>
 * </ol>
 * 失败一律降级为单意图：拆解是增强，不能成为新的失败点。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MultiIntentServiceImpl implements MultiIntentService {

    /**
     * 子问题最短字数。「材料？」这种碎片没有独立检索价值
     */
    private static final int MIN_LENGTH = 6;

    /**
     * 子问题最长字数。过长的子问题往往是把整句抄了一遍，说明没真正拆开
     */
    private static final int MAX_LENGTH = 40;

    /**
     * 并列标记词：出现这些词，提问很可能包含两件以上的事
     */
    private static final String[] MARKERS = {"另外", "顺便", "此外", "还有", "同时", "并且", "再问", "以及"};

    /**
     * 输出行首噪声：模型对「不要编号」的要求经常置若罔闻
     */
    private static final Pattern LEADING_NOISE = Pattern.compile("^[\\s\\-*•·\\d①-⑩]+[.、)）:：]?\\s*");

    /**
     * 行尾标点。模型拆出来的子问题常带原句的问号，检索时它是噪声词
     */
    private static final Pattern TRAILING_PUNCT = Pattern.compile("[\\s，。！？、；：,.!?;:]+$");

    private final ModelGateway modelGateway;

    private final RagProperties properties;

    // 虚拟线程而不是单线程执行器：调用方 future.get(4s) 超时后 cancel(true)，
    // 但 HttpURLConnection 的阻塞读不响应中断，单线程执行器的唯一 worker 会被
    // 挂起任务堵死、后续任务全部排队。虚拟线程一任务一线程，挂起只占自己。
    private final ExecutorService worker =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("multi-intent-", 0).factory());

    @Override
    public List<String> split(String question) {
        RagProperties.MultiIntent config = properties.getMultiIntent();
        if (!config.isEnabled() || question == null || question.isBlank()) {
            return List.of();
        }
        if (!looksCompound(question)) {
            return List.of();
        }

        Future<List<String>> future = worker.submit(() -> ask(question, config.getMaxSubQuestions()));
        try {
            List<String> result = future.get(config.getTimeoutMs(), TimeUnit.MILLISECONDS);
            if (!result.isEmpty()) {
                log.debug("多意图拆解：{} → {}", question, result);
            }
            return result;
        } catch (Exception e) {
            future.cancel(true);
            log.warn("多意图拆解跳过（{}），按单意图处理", e.getClass().getSimpleName());
            return List.of();
        }
    }

    /**
     * 启发式预筛：只回答「值不值得花一次模型调用」，不回答「是不是真的多意图」。
     * <p>
     * 判定宽松一点没关系（多花一次 1 秒的小模型调用），漏判才是问题——
     * 漏掉的复合提问会安静地只答一半，用户未必察觉。
     */
    public static boolean looksCompound(String question) {
        if (question == null) {
            return false;
        }
        int marks = 0;
        for (char c : question.toCharArray()) {
            if (c == '？' || c == '?') {
                marks++;
            }
        }
        if (marks >= 2) {
            return true;
        }
        for (String marker : MARKERS) {
            if (question.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private List<String> ask(String question, int limit) {
        String prompt = """
                你是高校问答系统的问题拆解器。判断学生的提问里是否包含多个**互不相同**的诉求。

                拆解规则：
                1. 只有确实问了多件不同的事才拆。同一件事的不同侧面对比不拆：
                   「转专业需要什么条件和材料」是一件事，不拆；
                   「转专业要什么条件，学费怎么算」是两件事，要拆。
                2. 子问题必须能独立成句，保留原句里的限定（年份、专业、部门、楼栋）。
                3. 子问题里的指代必须补全，不允许出现「它」「这个」「那」。
                4. 最多拆成 %d 个，每个不超过 %d 字，必须使用原句里出现过的说法，不要自行改写措辞。

                提问：%s

                输出格式（严格遵守，不要输出任何解释）：
                - 只有一个诉求：只输出一行大写字母 SINGLE
                - 多个诉求：每行一个子问题，按提问里的先后顺序，不要编号、不要引号
                """.formatted(limit, MAX_LENGTH, question);

        String text = modelGateway.callFast(new Prompt(prompt), "多意图拆解");
        return parse(text, question, limit);
    }

    /**
     * 解析模型输出。任何不合规的行直接丢弃而不是修补：
     * 拼错的子问题会把检索带偏，比少拆一个更糟。
     */
    public static List<String> parse(String text, String question, int limit) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : text.split("\\r?\\n")) {
            String line = TRAILING_PUNCT.matcher(
                    LEADING_NOISE.matcher(raw.trim()).replaceAll("").trim()).replaceAll("");
            if (line.isEmpty() || line.length() < MIN_LENGTH || line.length() > MAX_LENGTH) {
                continue;
            }
            // 模型没听懂指令、把原句抄回来时，不能把原句当子问题（等于多召回一次同样内容）
            if (line.equals(question.trim())) {
                continue;
            }
            if (line.toUpperCase().contains("SINGLE")) {
                return List.of();
            }
            unique.add(line);
        }
        if (unique.size() <= 1) {
            // 只拆出一条等于没拆：单条子问题会让召回向它偏移，反而不如用原句
            return List.of();
        }
        List<String> result = new ArrayList<>(unique);
        return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
    }
}
