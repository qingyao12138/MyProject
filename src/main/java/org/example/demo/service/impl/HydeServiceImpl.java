package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.config.RagProperties;
import org.example.demo.entity.ChatHistory;
import org.example.demo.service.HydeService;
import org.example.demo.service.ModelGateway;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * HyDE 假设答案生成。
 * <p>
 * 提示词的关键约束有三条，都是踩过的坑：
 * <ol>
 *   <li><b>要写成陈述句、公文体</b>：写口语或者写"这个问题应该看《学生手册》"都会让向量
 *       落回问句邻域，等于没有翻译；</li>
 *   <li><b>禁止编具体数字、电话、人名</b>：假设答案只用来检索，编造的具体值一旦把某份
 *       不相干的文件"吸"进候选池，反而淹掉真正的答案；</li>
 *   <li><b>长度限死</b>：超过 200 字以后向量被大量无关内容稀释，实测比不跑 HyDE 还差。</li>
 * </ol>
 * 超时策略与查询改写一致：独立线程 + {@code Future#get(timeout)}，超时直接放弃——
 * 这道工序只在低置信时触发，本来就是在救一个即将拒答的问题，不能因此把延迟拖长。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HydeServiceImpl implements HydeService {

    /**
     * 输出清洗：模型习惯加"假设答案是："这类引导语
     */
    private static final Pattern LEADING_LABEL = Pattern.compile(
            "^\\s*(假设答案|可能答案|答案|回复|内容)\\s*[:：]\\s*");

    private final ModelGateway modelGateway;

    private final RagProperties properties;

    // 虚拟线程而不是单线程执行器：调用方 future.get(4s) 超时后 cancel(true)，
    // 但 HttpURLConnection 的阻塞读不响应中断，单线程执行器的唯一 worker 会被
    // 挂起任务堵死、后续任务全部排队。虚拟线程一任务一线程，挂起只占自己。
    private final ExecutorService worker =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("hyde-", 0).factory());

    @Override
    public String hypothetical(String question, List<ChatHistory> priorTurns) {
        RagProperties.Hyde config = properties.getHyde();
        if (!config.isEnabled() || question == null || question.isBlank()) {
            return null;
        }
        // 降级期间不用本地 7B 写假设答案：它写出来的多是问句语体（"同学你好，关于……"），
        // 向量落回问句邻域，等于给向量通道塞了一条噪声查询
        if (modelGateway.degraded()) {
            log.info("云端模型降级中，跳过 HyDE");
            return null;
        }

        Future<String> future = worker.submit(() -> write(question, priorTurns, config.getMaxChars()));
        try {
            String text = future.get(config.getTimeoutMs(), TimeUnit.MILLISECONDS);
            if (text != null) {
                log.info("HyDE 假设答案（{} 字）：{}", text.length(), text);
            }
            return text;
        } catch (Exception e) {
            future.cancel(true);
            log.warn("HyDE 跳过（{}），沿用首轮检索结果", e.getClass().getSimpleName());
            return null;
        }
    }

    private String write(String question, List<ChatHistory> priorTurns, int maxChars) {
        String prompt = """
                你是高校知识库的检索助手。请针对下面的学生提问，写一段「学校资料里可能出现的答案」。

                要求：
                1. 用学校公文的语气写成陈述句，像《学生手册》《管理办法》里的条文段落。
                   不要出现「我」「你」「同学你问的」这类对话口吻。
                2. 只写这类问题通常涉及的方面：办理对象、条件、材料、流程、时间、地点、负责部门。
                3. 严禁编造具体数字、金额、电话号码、人名和精确日期。可以写「一般在三个工作日内」
                   「由学生工作处负责」这类通例表述，但不要造出具体的截止日期或联系方式。
                4. 全文 %d 字以内，一段连续文字，不要分点、不要小标题、不要换行、不要写「假设答案：」。
                5. 只输出这段文字，不要任何解释。

                学生提问：%s
                """.formatted(Math.max(60, maxChars), withContext(question, priorTurns));

        String text = modelGateway.callFast(new Prompt(prompt), "HyDE");
        return clean(text, maxChars);
    }

    /**
     * 追问场景下，模型只看到「那要带什么材料」写不出假设答案，
     * 把上一轮问句补进来当背景（不改变"学生提问"的主体）
     */
    private String withContext(String question, List<ChatHistory> priorTurns) {
        if (priorTurns == null || priorTurns.isEmpty() || question.length() > 12) {
            return question;
        }
        ChatHistory last = priorTurns.get(priorTurns.size() - 1);
        if (last.getQuestion() == null || last.getQuestion().isBlank()) {
            return question;
        }
        return question + "（上文问的是：" + last.getQuestion() + "）";
    }

    private String clean(String text, int maxChars) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String cleaned = LEADING_LABEL.matcher(text.trim()).replaceFirst("")
                .replaceAll("\\s*\\n\\s*", "")
                .trim();
        if (cleaned.length() < 20) {
            log.warn("HyDE 输出过短，放弃：{}", cleaned);
            return null;
        }
        return cleaned.length() > maxChars ? cleaned.substring(0, maxChars) : cleaned;
    }
}
