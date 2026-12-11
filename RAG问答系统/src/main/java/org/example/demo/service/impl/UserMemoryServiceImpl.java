package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.service.ModelGateway;
import org.example.demo.config.RagProperties;
import org.example.demo.entity.UserMemory;
import org.example.demo.mapper.UserMemoryMapper;
import org.example.demo.service.UserMemoryService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 用户长期记忆实现。
 * <p>
 * 抽取策略：显式指令（「记住……」）优先，其次规则匹配，最后（可选）交给小模型兜底。
 * 三种方式都不改回答内容，纯旁路写入，失败只记日志。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserMemoryServiceImpl implements UserMemoryService {

    /**
     * 显式指令：「记住：我在准备考研」
     */
    private static final Pattern EXPLICIT = Pattern.compile(
            "^(?:请|帮我)?(?:记住|记一下|记着|你要记住)[：:，,。\\s]*(.+)$");

    /**
     * 规则表：命中即写入。content 取整段（group 0），存下来就是一句自洽的话，便于人工核对。
     */
    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("我(?:是|在读|就读于)[^，。；？！]{2,24}?(?:学院|专业|班)"), "profile"),
            new Rule(Pattern.compile("我(?:是|在读)(?:大[一二三四]|研[一二三]|博[一二三四])"), "profile"),
            new Rule(Pattern.compile("我(?:的)?(?:专业|学院|年级|学号|姓名)(?:是|叫)[^，。；？！]{1,20}"), "profile"),
            new Rule(Pattern.compile("我[^，。；？！]{0,8}(?:考研|保研|考公|考编|考证|考雅思|考托福"
                    + "|参加[^，。；？！]{2,10}?考试|申请[^，。；？！]{2,10})"), "goal"),
            new Rule(Pattern.compile("我(?:喜欢|偏好|习惯|更愿意)[^，。；？！]{2,20}"), "preference"),
            new Rule(Pattern.compile("我(?:不喜欢|不想|讨厌|受不了)[^，。；？！]{2,20}"), "preference")
    );

    private static final int MAX_CONTENT = 200;

    /**
     * 分句首的意愿词：配合「整句里有我」判定，兜住「……，正在准备考研」这种跨分句表达
     */
    private static final Pattern GOAL_LEAD = Pattern.compile(
            "^(?:正在|在|准备|打算|计划|想)?(?:准备|打算)?(?:考研|保研|考公|考编|考证|考雅思|考托福)");

    private final UserMemoryMapper userMemoryMapper;
    private final RagProperties ragProperties;
    private final ModelGateway modelGateway;

    // 虚拟线程而不是单线程执行器：调用方 future.get(4s) 超时后 cancel(true)，
    // 但 HttpURLConnection 的阻塞读不响应中断，单线程执行器的唯一 worker 会被
    // 挂起任务堵死、后续任务全部排队。虚拟线程一任务一线程，挂起只占自己。
    private final ExecutorService worker =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("user-memory-extractor-", 0).factory());

    @Override
    public List<UserMemory> list(Long userId) {
        return userMemoryMapper.selectList(new LambdaQueryWrapper<UserMemory>()
                .eq(UserMemory::getUserId, userId)
                .orderByDesc(UserMemory::getHitCount)
                .orderByDesc(UserMemory::getUpdateTime));
    }

    @Override
    public UserMemory add(Long userId, String kind, String content, String sourceQuestion) {
        String text = normalize(content);
        if (text == null || text.isBlank()) {
            return null;
        }
        UserMemory existing = findSame(userId, text);
        if (existing != null) {
            return existing;
        }

        UserMemory memory = new UserMemory();
        memory.setUserId(userId);
        memory.setKind(kind == null || kind.isBlank() ? "fact" : kind);
        memory.setContent(text.length() > MAX_CONTENT ? text.substring(0, MAX_CONTENT) : text);
        memory.setSourceQuestion(truncate(sourceQuestion, 500));
        memory.setHitCount(0);
        try {
            userMemoryMapper.insert(memory);
            // 用户记忆内容（含学号等个人信息）降为 DEBUG：INFO 级会让用户原话全量进日志，
        // 等于把「SQL 日志泄露用户提问」换成「业务日志泄露用户隐私」
        log.debug("新增用户记忆 userId={} kind={} content={}", userId, memory.getKind(), memory.getContent());
            return memory;
        } catch (DuplicateKeyException e) {
            // 并发写入同一句话，按幂等处理
            return findSame(userId, text);
        }
    }

    @Override
    public boolean delete(Long userId, Long memoryId) {
        UserMemory memory = userMemoryMapper.selectById(memoryId);
        if (memory == null || !memory.getUserId().equals(userId)) {
            return false;
        }
        return userMemoryMapper.deleteById(memoryId) > 0;
    }

    @Override
    public int clear(Long userId) {
        return userMemoryMapper.delete(new LambdaQueryWrapper<UserMemory>()
                .eq(UserMemory::getUserId, userId));
    }

    @Override
    public List<UserMemory> recall(Long userId, String question, int limit) {
        if (!ragProperties.getMemory().isEnabled()) {
            return List.of();
        }
        List<UserMemory> all = list(userId);
        if (all.isEmpty()) {
            return List.of();
        }

        // 与当前问题有词面重合的记忆优先，其余按命中次数与新旧兜底，保证「我是大三的」这类身份长期在场
        Set<String> grams = bigrams(question);
        all.sort(Comparator
                .comparingInt((UserMemory memory) -> overlap(grams, bigrams(memory.getContent()))).reversed()
                .thenComparing(Comparator.comparingInt((UserMemory memory) ->
                        memory.getHitCount() == null ? 0 : memory.getHitCount()).reversed()));

        int size = Math.min(limit <= 0 ? ragProperties.getMemory().getTopN() : limit, all.size());
        List<UserMemory> picked = new ArrayList<>(all.subList(0, size));
        try {
            userMemoryMapper.increaseHit(picked.stream().map(UserMemory::getId).toList());
        } catch (Exception e) {
            log.debug("记忆命中计数失败：{}", e.getMessage());
        }
        return picked;
    }

    @Override
    public void rememberFromTurn(Long userId, String question, String answer) {
        if (!ragProperties.getMemory().isEnabled() || userId == null
                || question == null || question.isBlank()) {
            return;
        }
        worker.submit(() -> {
            try {
                extract(userId, question, answer);
            } catch (Exception e) {
                log.warn("记忆抽取失败：{}", e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------
    // 抽取
    // ------------------------------------------------------------------

    private void extract(Long userId, String question, String answer) {
        String query = question.trim();

        // 1. 显式指令，优先级最高
        Matcher explicit = EXPLICIT.matcher(query);
        if (explicit.matches()) {
            add(userId, guessKind(explicit.group(1)), explicit.group(1), query);
            return;
        }

        // 2. 规则匹配
        boolean hit = false;
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(query);
            while (matcher.find()) {
                String content = matcher.group();
                if (content != null && content.length() >= 3) {
                    add(userId, rule.kind(), content.trim(), query);
                    hit = true;
                }
            }
        }

        // 「我是 X 学院的学生，正在准备考研」这类句子，「我」只出现在前半句，
        // 后半句靠分句首的意愿词判定归属：整句里有「我」，才认为这个目标属于提问者。
        if (query.contains("我")) {
            for (String clause : query.split("[，,。；;！？]")) {
                String text = clause.trim();
                if (!text.isEmpty() && GOAL_LEAD.matcher(text).find()) {
                    add(userId, "goal", text, query);
                    hit = true;
                }
            }
        }
        if (hit) {
            return;
        }

        // 3. 模型兜底：只对第一人称的句子调用，避免每轮都多打一次模型
        if (ragProperties.getMemory().isLlmExtract() && query.contains("我")) {
            extractByModel(userId, query, answer);
        }
    }

    /**
     * 让模型只做「抽事实」这一件事，输出约定格式，解析失败就放弃，不重试
     */
    private void extractByModel(Long userId, String question, String answer) {
        String prompt = """
                从下面的对话里抽出「关于提问者本人的、值得长期记住的事实」。
                只抽身份（学院/年级/专业）、目标（考研/考证/求职）、偏好这四类，其他一律不抽。
                每条一行，格式：类型|事实
                类型只能是 profile、goal、preference 三者之一。
                没有可抽的内容就只输出 NONE。

                提问：%s
                回答：%s
                """.formatted(question, truncate(answer, 200));

        String raw;
        try {
            raw = modelGateway.callFast(new org.springframework.ai.chat.prompt.Prompt(prompt), "记忆抽取");
        } catch (Exception e) {
            log.debug("模型抽取记忆失败，跳过：{}", e.getMessage());
            return;
        }
        if (raw == null || raw.isBlank() || raw.contains("NONE")) {
            return;
        }
        for (String line : raw.split("\\r?\\n")) {
            String item = line.trim();
            if (item.isEmpty() || !item.contains("|")) {
                continue;
            }
            String[] parts = item.split("\\|", 2);
            String kind = parts[0].replaceAll("[^a-z]", "");
            String content = parts[1].trim();
            if (List.of("profile", "goal", "preference").contains(kind) && content.length() >= 2) {
                add(userId, kind, content, question);
            }
        }
    }

    private String guessKind(String content) {
        if (content.contains("学院") || content.contains("专业") || content.contains("级")
                || content.contains("班")) {
            return "profile";
        }
        if (content.contains("准备") || content.contains("打算") || content.contains("考")) {
            return "goal";
        }
        if (content.contains("喜欢") || content.contains("偏好") || content.contains("习惯")) {
            return "preference";
        }
        return "fact";
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private UserMemory findSame(Long userId, String content) {
        return userMemoryMapper.selectOne(new LambdaQueryWrapper<UserMemory>()
                .eq(UserMemory::getUserId, userId)
                .eq(UserMemory::getContent, content)
                .last("LIMIT 1"));
    }

    private String normalize(String text) {
        if (text == null) {
            return null;
        }
        return text.replaceAll("[\\r\\n]+", " ")
                .replaceAll("^[\\s：:，,。]+", "")
                .replaceAll("[\\s。；;]+$", "")
                .trim();
    }

    private String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }

    /**
     * 中文按二字切分做词面重合度，足够区分「我是大三」和「补办校园卡」，也不引入分词依赖
     */
    private Set<String> bigrams(String text) {
        Set<String> grams = new LinkedHashSet<>();
        if (text == null) {
            return grams;
        }
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^\\u4e00-\\u9fa5a-z0-9]", "");
        for (int i = 0; i + 1 < cleaned.length(); i++) {
            grams.add(cleaned.substring(i, i + 2));
        }
        return grams;
    }

    private int overlap(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> smaller = a.size() < b.size() ? a : b;
        Set<String> bigger = smaller == a ? b : a;
        int count = 0;
        for (String gram : smaller) {
            if (bigger.contains(gram)) {
                count++;
            }
        }
        return count;
    }

    private record Rule(Pattern pattern, String kind) {
    }
}
