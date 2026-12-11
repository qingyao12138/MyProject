package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.entity.ChatHistory;
import org.example.demo.entity.NavCandidate;
import org.example.demo.entity.Navigation;
import org.example.demo.mapper.ChatHistoryMapper;
import org.example.demo.mapper.NavCandidateMapper;
import org.example.demo.mapper.NavigationMapper;
import org.example.demo.service.NavCandidateService;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 高频问答聚合成导航卡片。
 * <p>
 * 流程：拉窗口内问答 → 归一化去重 → 向量化 → 贪心聚类（余弦相似度）
 * → 会话数达阈值的簇生成候选卡片 → 管理员审核 → 通过则写 navigation。
 * <p>
 * 两个刻意的设计：
 * <ul>
 *   <li><b>按会话数而不是提问次数</b>：一个人追问十遍不代表十个人有需求，
 *       session_count 才反映「有多少人遇到这件事」。</li>
 *   <li><b>只生成候选、不直接上架</b>：自动整理的内容没人确认过，
 *       步骤或部门写错会误导学生，导航页是照着办的地方，错一条比没有更糟。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NavCandidateServiceImpl implements NavCandidateService {

    /** 统计窗口：只沉淀近三个月的问题，避免陈年旧问题反复冒出来 */
    private static final int WINDOW_DAYS = 90;
    /** 达到多少个不同会话才认为「问得够多」 */
    private static final int MIN_SESSIONS = 3;
    /** 两问向量余弦相似度达到多少算同一件事。
     *  0.85 会把「宿舍灯坏了」和「宿舍水管漏水」判成两件事，而它们在办事导航里
     *  其实是同一张「宿舍报修」卡片；0.80 能合并同主题的不同细节，又不会把
     *  「图书馆开门时间」和「图书馆怎么借书」混在一起。 */
    private static final double SIMILARITY = 0.80;
    /** 向量服务不可用时的兜底：字符 2-gram 余弦相似度阈值 */
    private static final double TEXT_SIMILARITY = 0.30;
    /** 单次扫描最多生成多少张候选，防止一口气刷屏 */
    private static final int MAX_CARDS = 20;
    /** 单次扫描最多处理多少个不同问题 */
    private static final int MAX_KEYS = 500;
    /** 卡片里最多展示几种问法 */
    private static final int SAMPLE_LIMIT = 6;

    private static final Pattern NOISE = Pattern.compile(
            "[\\s\\p{Punct}，。！？、；：\"'“”‘’（）《》【】…—～·,.]");
    /**
     * 通用 2-gram：只表疑问或办事动作，不含事项主体。
     * 聚类时先把它们剔除，要求两问共享至少一个「实义片段」——
     * 否则「校园卡丢了怎么补办」和「毕业证遗失了怎么补办」句式一模一样，
     * 向量相似度能到 0.85 以上，但它们是两个完全不同的办事事项。
     */
    private static final Set<String> COMMON_BIGRAMS = Set.of(
            "怎么", "么办", "什么", "么材", "材料", "需要", "要什", "如何", "哪里", "哪儿",
            "可以", "是否", "多久", "多少", "流程", "手续", "请问", "学校", "我们", "你们",
            "一下", "告诉", "知道", "能否", "么样", "怎样", "么做", "办法", "办理", "补办",
            "报修", "么报", "申请", "咨询", "现在", "时候", "时间", "了怎", "么补", "么申");
    private static final Set<String> SMALL_TALK = Set.of(
            "你好", "您好", "在吗", "hello", "hi", "测试", "test", "谢谢", "谢谢了");

    private final NavCandidateMapper candidateMapper;
    private final NavigationMapper navigationMapper;
    private final ChatHistoryMapper chatHistoryMapper;
    private final EmbeddingModel embeddingModel;

    // ------------------------------------------------------------------ 扫描

    @Override
    public Map<String, Object> scan() {
        LocalDateTime since = LocalDateTime.now().minusDays(WINDOW_DAYS);
        List<ChatHistory> rows = chatHistoryMapper.selectList(
                new LambdaQueryWrapper<ChatHistory>()
                        .ge(ChatHistory::getCreateTime, since)
                        .isNotNull(ChatHistory::getQuestion)
                        .orderByDesc(ChatHistory::getCreateTime));

        // 归一化后精确分组：完全相同的问题先合在一起
        Map<String, List<ChatHistory>> groups = new LinkedHashMap<>();
        for (ChatHistory row : rows) {
            String key = normalize(row.getQuestion());
            if (!worthCounting(key)) {
                continue;
            }
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
            if (groups.size() >= MAX_KEYS) {
                break;
            }
        }
        if (groups.isEmpty()) {
            return result(0, 0, 0, "近 " + WINDOW_DAYS + " 天没有可统计的提问");
        }

        List<String> keys = new ArrayList<>(groups.keySet());
        List<float[]> vectors = embedQuietly(keys);

        // 贪心聚类：和已有簇中最相似的比，超过阈值就并进去。
        // 有向量用语义相似度；向量服务没起时用字符 2-gram 兜底，字面相近的仍能合并
        List<Cluster> clusters = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            List<ChatHistory> sameKeyRows = groups.get(key);
            Cluster target = null;
            if (vectors != null) {
                double best = SIMILARITY;
                for (Cluster c : clusters) {
                    if (!shareSubject(key, c.seedKey)) {
                        continue;
                    }
                    double sim = cosine(vectors.get(i), c.vector);
                    if (sim >= best) {
                        best = sim;
                        target = c;
                    }
                }
            } else {
                double best = TEXT_SIMILARITY;
                for (Cluster c : clusters) {
                    if (!shareSubject(key, c.seedKey)) {
                        continue;
                    }
                    double sim = textSimilarity(key, c.seedKey);
                    if (sim >= best) {
                        best = sim;
                        target = c;
                    }
                }
            }
            if (target == null) {
                target = new Cluster(vectors == null ? null : vectors.get(i), key);
                clusters.add(target);
            }
            target.add(key, sameKeyRows);
        }

        clusters.sort((a, b) -> Integer.compare(b.sessionCount(), a.sessionCount()));

        int created = 0;
        int skipped = 0;
        for (Cluster c : clusters) {
            if (c.sessionCount() < MIN_SESSIONS) {
                skipped++;
                continue;
            }
            if (created >= MAX_CARDS) {
                break;
            }
            String clusterKey = md5(c.representKey());
            Long exists = candidateMapper.selectCount(
                    new LambdaQueryWrapper<NavCandidate>()
                            .eq(NavCandidate::getClusterKey, clusterKey));
            if (exists != null && exists > 0) {
                skipped++;
                continue;
            }
            candidateMapper.insert(buildCard(c, clusterKey));
            created++;
        }

        log.info("高频问题扫描完成：问题 {} 组，候选簇 {} 个，新建 {} 张，跳过 {} 个",
                keys.size(), clusters.size(), created, skipped);
        return result(created, clusters.size(), skipped,
                "扫描 " + keys.size() + " 组问题，新建 " + created + " 张候选");
    }

    private Map<String, Object> result(int created, int clusters, int skipped, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("created", created);
        data.put("clusters", clusters);
        data.put("skipped", skipped);
        data.put("message", message);
        return data;
    }

    /** 向量化失败不阻断流程：退化成「完全相同的问题才算一簇」，仍然能用 */
    private List<float[]> embedQuietly(List<String> keys) {
        try {
            List<float[]> out = new ArrayList<>(keys.size());
            int batch = 32;
            for (int i = 0; i < keys.size(); i += batch) {
                out.addAll(embeddingModel.embed(keys.subList(i, Math.min(i + batch, keys.size()))));
            }
            return out;
        } catch (Exception e) {
            log.warn("问题向量化失败，本次退化为精确文本聚类：{}", e.toString());
            return null;
        }
    }

    // ------------------------------------------------------------------ 审核

    @Override
    public List<NavCandidate> list(Integer status) {
        LambdaQueryWrapper<NavCandidate> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(NavCandidate::getStatus, status);
        }
        wrapper.orderByDesc(NavCandidate::getCreateTime);
        return candidateMapper.selectList(wrapper);
    }

    @Override
    public long countPending() {
        Long n = candidateMapper.selectCount(
                new LambdaQueryWrapper<NavCandidate>().eq(NavCandidate::getStatus, 0));
        return n == null ? 0 : n;
    }

    @Override
    public void updateDraft(Long id, NavCandidate draft) {
        NavCandidate c = requirePending(id);
        if (draft.getTitle() != null && !draft.getTitle().isBlank()) {
            c.setTitle(draft.getTitle().trim());
        }
        c.setSteps(draft.getSteps());
        c.setMaterials(draft.getMaterials());
        c.setDepartment(draft.getDepartment());
        c.setContact(draft.getContact());
        candidateMapper.updateById(c);
    }

    @Override
    @Transactional
    public Map<String, Object> approve(Long id, NavCandidate override, Long reviewerId) {
        NavCandidate c = requirePending(id);

        Navigation nav = new Navigation();
        nav.setTitle(firstNonBlank(override == null ? null : override.getTitle(), c.getTitle()));
        nav.setSteps(firstNonBlank(override == null ? null : override.getSteps(), c.getSteps()));
        nav.setMaterials(firstNonBlank(override == null ? null : override.getMaterials(), c.getMaterials()));
        nav.setDepartment(firstNonBlank(override == null ? null : override.getDepartment(), c.getDepartment()));
        nav.setContact(firstNonBlank(override == null ? null : override.getContact(), c.getContact()));
        nav.setSource("高频问答沉淀：" + c.getSessionCount() + " 个会话 / " + c.getAskCount() + " 次提问");
        navigationMapper.insert(nav);

        c.setStatus(1);
        c.setNavId(nav.getId());
        c.setReviewerId(reviewerId);
        c.setReviewTime(LocalDateTime.now());
        candidateMapper.updateById(c);

        log.info("导航候选 {} 审核通过，已上架导航 {}「{}」", id, nav.getId(), nav.getTitle());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("navId", nav.getId());
        data.put("title", nav.getTitle());
        return data;
    }

    @Override
    public void reject(Long id, Long reviewerId) {
        NavCandidate c = requirePending(id);
        c.setStatus(2);
        c.setReviewerId(reviewerId);
        c.setReviewTime(LocalDateTime.now());
        candidateMapper.updateById(c);
    }

    private NavCandidate requirePending(Long id) {
        NavCandidate c = candidateMapper.selectById(id);
        if (c == null) {
            throw new RuntimeException("候选卡片不存在");
        }
        if (c.getStatus() == null || c.getStatus() != 0) {
            throw new RuntimeException("该卡片已经审核过了");
        }
        return c;
    }

    // ------------------------------------------------------------------ 卡片生成

    private NavCandidate buildCard(Cluster c, String clusterKey) {
        // 代表答案取「信息量最大」的那条：太短的答案可能只是“请咨询××处”
        ChatHistory best = c.rows.stream()
                .filter(r -> r.getAnswer() != null && !r.getAnswer().isBlank())
                .max(Comparator.comparingInt(r -> Math.min(r.getAnswer().length(), 1200)))
                .orElse(c.rows.get(0));

        NavCandidate card = new NavCandidate();
        card.setClusterKey(clusterKey);
        // 标题取「问得最多」的那句问法，步骤取「信息量最大」的那条答案
        card.setTitle(shortTitle(c.representQuestion()));
        card.setSteps(extractSteps(best.getAnswer()));
        card.setMaterials("");
        card.setDepartment("");
        card.setContact("");
        card.setSampleQuestions(c.sampleQuestions());
        card.setAskCount(c.askCount());
        card.setSessionCount(c.sessionCount());
        card.setStatus(0);
        return card;
    }

    private static String shortTitle(String question) {
        if (question == null) {
            return "未命名事项";
        }
        String t = question.trim().replaceAll("[？?。！!\\s]+$", "");
        if (t.length() > 40) {
            t = t.substring(0, 40) + "…";
        }
        return t.isEmpty() ? "未命名事项" : t;
    }

    /** 从答案里取前 10 个非空行作为步骤初稿，管理员审核时再改 */
    private static String extractSteps(String answer) {
        if (answer == null || answer.isBlank()) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        for (String line : answer.replace("\r", "").split("\n")) {
            String s = line.trim();
            if (s.isEmpty()) {
                continue;
            }
            if (s.length() > 150) {
                s = s.substring(0, 150) + "…";
            }
            lines.add(s);
            if (lines.size() >= 10) {
                break;
            }
        }
        return String.join("\n", lines);
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    // ------------------------------------------------------------------ 文本处理

    private static String normalize(String q) {
        if (q == null) {
            return "";
        }
        return NOISE.matcher(q.trim().toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private static boolean worthCounting(String q) {
        if (q.length() < 5 || SMALL_TALK.contains(q)) {
            return false;
        }
        // 短指代型追问（“那要多久”“这个怎么办”）脱离上下文没有意义，不参与聚类
        return !(q.length() < 12 && q.matches("^(那|这|它|他|她|然后|还有|所以|但是).*"));
    }

    private static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            return 0;
        }
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return na == 0 || nb == 0 ? 0 : dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    /** 字符 2-gram 余弦相似度：不依赖分词和向量服务，短中文问题足够用 */
    private static double textSimilarity(String a, String b) {
        if (a == null || b == null || a.length() < 2 || b.length() < 2) {
            return 0;
        }
        Set<String> ga = bigrams(a);
        Set<String> gb = bigrams(b);
        Set<String> inter = new HashSet<>(ga);
        inter.retainAll(gb);
        return inter.size() / Math.sqrt((double) ga.size() * gb.size());
    }

    private static Set<String> bigrams(String s) {
        Set<String> set = new HashSet<>();
        for (int i = 0; i + 1 < s.length(); i++) {
            set.add(s.substring(i, i + 2));
        }
        return set;
    }

    /** 去掉通用疑问/动作词后，两问是否还有共同片段（即说的是同一个事项） */
    private static boolean shareSubject(String a, String b) {
        Set<String> sb = subjectBigrams(b);
        for (String g : subjectBigrams(a)) {
            if (sb.contains(g)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> subjectBigrams(String s) {
        Set<String> set = bigrams(s);
        set.removeAll(COMMON_BIGRAMS);
        return set;
    }

    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    /** 一个相似问题簇 */
    private static final class Cluster {
        private final float[] vector;
        /** 建簇时的第一个问题（归一化），向量不可用时作为文本相似度基准 */
        private final String seedKey;
        private final Set<String> sessions = new HashSet<>();
        private final List<ChatHistory> rows = new ArrayList<>();
        private final Map<String, Integer> keyCount = new LinkedHashMap<>();

        Cluster(float[] vector, String seedKey) {
            this.vector = vector;
            this.seedKey = seedKey;
        }

        void add(String key, List<ChatHistory> list) {
            keyCount.merge(key, list.size(), Integer::sum);
            rows.addAll(list);
            for (ChatHistory r : list) {
                sessions.add(r.getSessionId() == null || r.getSessionId().isBlank()
                        ? "u" + r.getUserId()
                        : r.getSessionId());
            }
        }

        int sessionCount() {
            return sessions.size();
        }

        int askCount() {
            return rows.size();
        }

        String representKey() {
            return keyCount.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse("");
        }

        /** 问得最多的那句原始问法（保留原始措辞，比归一化文本更像人话） */
        String representQuestion() {
            String key = representKey();
            for (ChatHistory r : rows) {
                if (r.getQuestion() != null && key.equals(normalize(r.getQuestion()))) {
                    return r.getQuestion();
                }
            }
            return rows.isEmpty() ? "未命名事项" : rows.get(0).getQuestion();
        }

        String sampleQuestions() {
            LinkedHashSet<String> uniq = new LinkedHashSet<>();
            for (ChatHistory r : rows) {
                String q = r.getQuestion() == null ? "" : r.getQuestion().trim();
                if (!q.isEmpty()) {
                    uniq.add(q);
                }
                if (uniq.size() >= SAMPLE_LIMIT) {
                    break;
                }
            }
            return String.join("\n", uniq);
        }
    }
}
