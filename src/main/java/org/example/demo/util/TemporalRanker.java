package org.example.demo.util;

import lombok.extern.slf4j.Slf4j;
import org.example.demo.vo.RetrievedChunk;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

/**
 * 时效性收敛：把「同一条通知的历年版本」折叠成最新那一版。
 * <p>
 * 解决的实际问题：教务处每年发一次《关于开展普通话水平测试的通知》，2017 到 2026 十几篇
 * 标题只差年份、正文措辞高度重复，在向量空间里几乎重合（余弦相似度 0.95 以上，
 * 交叉编码重排的分差常年在 0.005 以内）。任何纯语义的排序方法都无法区分它们，
 * 只能靠元数据里的时间信息来判定哪一份才是现行有效版本。
 * <p>
 * 收敛规则：
 * <ol>
 *   <li>把标题（去掉年份、季度、批次、"工作"等修饰词）相同或高度相似的块归为一族；</li>
 *   <li>族内只保留发布年份最大的那一条，并由它继承族内最高的排序分，</li>
 *       这样它不会因为原本次序靠后而被 topK 截断；</li>
 *   <li>提问里明确写了年份（如"2019年普通话考试"）时不做收敛，尊重用户的显式指定；
 *   </li>
 *   <li>"校内考生"与"社会考生"视为不同族，避免用校内版回答社会考生的问题。</li>
 * </ol>
 */
@Slf4j
public final class TemporalRanker {

    /**
     * 年份：2017年 / 2017级 / 2017-09 都算
     */
    private static final Pattern YEAR_PATTERN = Pattern.compile("(20\\d{2})\\s*[年级\\-/]");

    /**
     * 问句里显式指定的年份，命中就不收敛
     */
    private static final Pattern ASK_YEAR_PATTERN = Pattern.compile("20\\d{2}\\s*年");

    /**
     * 标题归一化要剥离的修饰词
     */
    private static final Pattern TITLE_NOISE = Pattern.compile(
            "转发教务处|转发|教务处|关于|开展|上半年|下半年|春季|秋季"
                    + "|第[一二三四五六七八九十\\d]+批|工作|的|的?通知|报名");

    /**
     * 标题归一化只保留汉字、字母和数字。
     * <p>
     * 不能用 {@code \p{Punct}} 去标点——它只覆盖 ASCII 标点，中文引号、书名号会留下来，
     * 让「“普通话水平测试”」和「普通话水平测试」算成两个不同的标题。
     */
    private static final Pattern PUNCTUATION = Pattern.compile("[^\\u4e00-\\u9fa5a-zA-Z0-9]");

    /**
     * 考生类型标记：同族判定时必须一致
     */
    private static final Pattern CANDIDATE_TYPE = Pattern.compile("校内|社会|校外");

    /**
     * 同族判定阈值（LCS 占较短标题的比例）
     */
    private static final double FAMILY_SIMILARITY = 0.8;

    /**
     * 同族标题允许的长度差（归一化后的字符数）。
     * <p>
     * 没有这道闸时，凡是「短标题的每个字都按顺序出现在长标题里」的两篇就会被判成一家：
     * 《物理与电子工程学院_学院简介》与《物理与电子工程学院_物理与电子工程学院专业设置简介》
     * 的 LCS 相似度是 1.0（前者是后者的子序列），于是「学院简介」被当成「专业设置简介」的
     * 旧版本折叠掉——问「物电有哪些专业」时，答案页在候选池阶段就消失了。
     * <p>
     * 真正的历年版本，标题差别只在年份和批次（`第N批`、`上半年` 已被 TITLE_NOISE 剥掉），
     * 归一化后长度差一般不超过 2~3 字。6 字给「（第二轮）」「补充通知」这类留了余量。
     */
    private static final int MAX_TITLE_LEN_DIFF = 6;

    /**
     * 参与同族判定的最短标题长度，太短的标题容易误判
     */
    private static final int MIN_TITLE_LENGTH = 6;

    /**
     * 同一族最多保留的分块数。
     * <p>
     * 全留会让一个族占满重排候选池、拖垮重排耗时；只留一块又可能选中不含答案的段落，
     * 两块是折中：既给重排留了挑选余地，又不至于挤掉别的资料。
     */
    private static final int MAX_BLOCKS_PER_FAMILY = 2;

    /**
     * 时间衰减率：每早一年扣掉当年分数的 0.3%，12 年累计 3.6%。
     * <p>
     * 系数刻意取得很小：它的职责只是「打平时让新的赢」，不是「新的永远优先」。
     * 它必须按比例扣，不能按固定值扣——见 {@link #freshnessAdjusted}。
     */
    private static final double FRESHNESS_RATE = 0.003;

    /**
     * 时间衰减的封顶年数，再老的资料也不额外惩罚
     */
    private static final int MAX_AGE = 12;

    private TemporalRanker() {
    }

    /**
     * 解析文档的发布年份：优先看文件名（历年通知的标题里都带年份），
     * 文件名没有就从正文里取出现的最晚年份；都取不到返回 null。
     * <p>
     * 供 prompt 标注资料年份使用，防止模型把 2017 年的报名时间当成今年的。
     */
    public static Integer publishYear(String name, String content) {
        return Meta.of(name, content).year();
    }

    /**
     * 标题归一化后的标识：去掉文章 id、扩展名、年份和"关于/通知"一类修饰词。
     * <p>
     * 同一份文件被多个栏目各挂一次时，抓取下来的文件名只差尾部的文章 id，
     * 归一化后完全相同。检索侧用它来判断"这几块是不是同一篇文档"，
     * 从而避免同一个文档的多个副本占满重排候选池和 topK。
     *
     * @return 归一化标题；取不到文件名时返回空串
     */
    public static String titleKey(String name) {
        return Meta.of(name, null).core();
    }

    /**
     * 对已排序的候选做同族收敛，返回收敛后的列表（仍按排序分降序）。
     *
     * @param ranked   已按 finalScore 降序的候选
     * @param nameById documentId 到文件名的映射，取不到名字的块原样保留
     * @param query    用户原始问题，用于判断是否显式指定了年份
     * @param topK     需要的条数上限
     */
    public static List<RetrievedChunk> converge(List<RetrievedChunk> ranked,
                                                Map<Long, String> nameById,
                                                String query,
                                                int topK) {
        return converge(ranked, nameById, query, topK, RetrievedChunk::getFinalScore);
    }

    /**
     * 同一套收敛逻辑作用于指定的分数维度。
     * <p>
     * 需要在重排之前收敛时传 {@code RetrievedChunk::getFusedScore}：
     * 历年同名通知会挤占重排候选池，最新那版可能连重排都进不去，必须先按融合分折叠一次。
     */
    public static List<RetrievedChunk> converge(List<RetrievedChunk> ranked,
                                                Map<Long, String> nameById,
                                                String query,
                                                int topK,
                                                ToDoubleFunction<RetrievedChunk> scoreOf) {
        return converge(ranked, nameById, null, query, topK, scoreOf);
    }

    /**
     * 带「权威年份」的收敛。
     * <p>
     * 不给 {@code yearById} 时，年份靠文件名和正文猜：文件名里的年份可能是届次
     * （`2024届毕业生…`），正文里的最大年份可能是「2025级新生」这种未来时间，
     * 两种猜法都会把过期通知当新的留下。
     * 数据库里的 `documents.published_at` 是从正文明确日期抽出来的，可信度更高，
     * 有值时以它为准，没有才退回猜。
     *
     * @param yearById documentId 到发文年份，取不到或为空时沿用原有猜法
     */
    public static List<RetrievedChunk> converge(List<RetrievedChunk> ranked,
                                                Map<Long, String> nameById,
                                                Map<Long, Integer> yearById,
                                                String query,
                                                int topK,
                                                ToDoubleFunction<RetrievedChunk> scoreOf) {
        if (ranked == null || ranked.size() <= 1) {
            return ranked;
        }
        if (ASK_YEAR_PATTERN.matcher(query == null ? "" : query).find()) {
            // 用户点名要某一年的资料，收敛反而会误伤
            log.info("时效收敛跳过：提问已显式指定年份，问题={}", query);
            return ranked;
        }

        // 年份先按文档聚合：同一篇通知的不同分块，有的段落提了年份、有的没提，
        // 逐块判断会让"没提年份的那一块"因为 year=null 被当作未知而逃过淘汰。
        Map<Long, Integer> docYears = new HashMap<>();
        for (RetrievedChunk chunk : ranked) {
            if (chunk.getDocumentId() == null) {
                continue;
            }
            Integer known = yearById == null ? null : yearById.get(chunk.getDocumentId());
            Integer year = known != null
                    ? known
                    : Meta.of(nameById.get(chunk.getDocumentId()), chunk.getContent()).year();
            if (year != null) {
                docYears.merge(chunk.getDocumentId(), year, Math::max);
            }
        }

        List<Family> families = new ArrayList<>();
        for (RetrievedChunk chunk : ranked) {
            String name = nameById.get(chunk.getDocumentId());
            Meta meta = Meta.of(name, chunk.getContent());
            Integer docYear = chunk.getDocumentId() == null ? null : docYears.get(chunk.getDocumentId());
            if (docYear != null && !docYear.equals(meta.year())) {
                meta = new Meta(docYear, meta.core(), meta.candidateType());
            }
            Family target = null;
            for (Family family : families) {
                if (family.accepts(meta)) {
                    target = family;
                    break;
                }
            }
            if (target == null) {
                target = new Family(meta);
                families.add(target);
            }
            target.add(chunk, meta);
        }

        // 族间按族内最高分排序，族内保持原有次序（最新那一版的多个分块都留下，
        // 否则"同一篇通知的正文块"会被压缩成一块，反而可能选中不相关的段落）
        families.sort(Comparator.comparingDouble((Family family) -> family.best(scoreOf)).reversed());

        List<RetrievedChunk> result = new ArrayList<>();
        Map<Family, List<RetrievedChunk>> keptByFamily = new HashMap<>();
        for (Family family : families) {
            List<RetrievedChunk> kept = family.survivors(scoreOf);
            keptByFamily.put(family, kept);
            result.addAll(kept);
        }

        traceFamilies(families, keptByFamily, ranked, nameById);

        // 硬收敛只能处理"标题几乎一样"的历年版本。像「2020届毕业生普通话水平测试预报名」
        // 这种业务变体，标题差异大到不会被归为同族，但同样是过期通知。
        // 对这类情况改用轻微的时间衰减：只在与更近的资料几乎并列时改变胜负，不推翻明显的相关性差距。
        int thisYear = LocalDate.now().getYear();
        Map<RetrievedChunk, Integer> years = new HashMap<>();
        for (Family family : families) {
            family.collectYears(years);
        }
        result.sort(Comparator.comparingDouble((RetrievedChunk chunk) ->
                freshnessAdjusted(scoreOf.applyAsDouble(chunk), years.get(chunk), thisYear)).reversed());

        long dropped = ranked.size() - result.size();
        if (dropped > 0) {
            log.info("时效收敛：{} 个候选折叠为 {} 个（同族旧版本被最新版本取代 {})",
                    ranked.size(), result.size(), dropped);
        }
        return result.size() > topK ? new ArrayList<>(result.subList(0, topK)) : result;
    }

    /**
     * 链路追踪专用：说明目标文档落在哪个族、族内最新年份、是否被淘汰、族里留下了谁。
     * <p>
     * 有了这几行，「gold 在候选池折叠时消失」就能立刻区分成两种情况：
     * 被同族更新版本正确取代（业务上对，评测判错），还是被误并的族按年份误杀（真 bug）。
     */
    private static void traceFamilies(List<Family> families,
                                      Map<Family, List<RetrievedChunk>> keptByFamily,
                                      List<RetrievedChunk> input,
                                      Map<Long, String> nameById) {
        Long target = RetrievalTrace.targetDocId();
        if (target == null) {
            return;
        }
        if (input.stream().noneMatch(chunk -> Objects.equals(chunk.getDocumentId(), target))) {
            RetrievalTrace.note("时效收敛：目标文档不在此次收敛的输入里（上一步已被淘汰）");
            return;
        }
        for (Family family : families) {
            if (!family.containsDoc(target)) {
                continue;
            }
            List<RetrievedChunk> kept = keptByFamily.getOrDefault(family, List.of());
            boolean survived = kept.stream().anyMatch(chunk -> Objects.equals(chunk.getDocumentId(), target));
            List<String> keptNames = kept.stream()
                    .map(chunk -> nameById.get(chunk.getDocumentId()))
                    .filter(Objects::nonNull)
                    .distinct()
                    .limit(3)
                    .toList();
            RetrievalTrace.note("时效收敛：同族 " + family.members.size() + " 条，族内最新年份 "
                    + family.newestYear() + "，目标" + (survived ? "保留" : "被淘汰")
                    + "；族内留下 " + String.join(" | ", keptNames));
        }
    }

    /**
     * 按发布年份做轻微衰减：每早一年扣掉当年分数的 0.3%，最多扣到 12 年前。
     * <p>
     * 必须是**比例**而不是固定减法。这个函数会被两处调用，而两处的分数量级差两个数量级：
     * 最终重排分在 0~1，候选池折叠时的 RRF 融合分只有 1/(60+名次) ≈ 0.008~0.016。
     * 早期版本写的是 {@code score - age * 0.003}，在重排分上确实是「轻微」的 3.6%，
     * 落到融合分上却是：2013 年的文档 age=12 扣 0.036，而整个分数才 0.016——
     * 扣完变成负数，直接从第 2 名沉到第 41 名，正确资料就此消失在候选池里。
     * <p>
     * 改成乘法后，两种尺度上都是「扣 3.6%」，量纲无关。
     */
    private static double freshnessAdjusted(double score, Integer year, int thisYear) {
        if (year == null) {
            return score;
        }
        int age = Math.min(Math.max(0, thisYear - year), MAX_AGE);
        return score * (1 - age * FRESHNESS_RATE);
    }

    /**
     * 一个文档标题的解析结果
     */
    private record Meta(Integer year, String core, String candidateType) {

        static Meta of(String name, String content) {
            String title = fileName(name);
            Integer year = firstYear(title);
            if (year == null) {
                year = maxYear(content);
            }
            return new Meta(year, normalize(title), candidateType(title));
        }

        private static String fileName(String name) {
            if (name == null || name.isBlank()) {
                return "";
            }
            String text = name;
            for (String suffix : new String[]{".htm.txt", ".html.txt", ".txt", ".docx", ".doc", ".pdf", ".xlsx", ".xls"}) {
                if (text.toLowerCase().endsWith(suffix)) {
                    text = text.substring(0, text.length() - suffix.length());
                    break;
                }
            }
            // 抓取时会在文件名尾部拼上文章 id，如 _25681，不属于标题
            return text.replaceFirst("_\\d+$", "");
        }

        private static Integer firstYear(String title) {
            Matcher matcher = YEAR_PATTERN.matcher(title + "年");
            return matcher.find() ? Integer.parseInt(matcher.group(1)) : null;
        }

        /**
         * 正文里的年份取最大者：老通知常在正文里写"2015级…2017级专升本"，
         * 发文年份通常就是出现的最晚年份。
         */
        private static Integer maxYear(String content) {
            if (content == null || content.isBlank()) {
                return null;
            }
            Matcher matcher = YEAR_PATTERN.matcher(content);
            Integer max = null;
            while (matcher.find()) {
                int value = Integer.parseInt(matcher.group(1));
                if (max == null || value > max) {
                    max = value;
                }
            }
            return max;
        }

        private static String normalize(String title) {
            String text = title.replaceAll("20\\d{2}年?", "");
            text = TITLE_NOISE.matcher(text).replaceAll("");
            text = PUNCTUATION.matcher(text).replaceAll("");
            return text;
        }

        private static String candidateType(String title) {
            Matcher matcher = CANDIDATE_TYPE.matcher(title);
            return matcher.find() ? matcher.group() : "";
        }
    }

    /**
     * 一族同标题的历年版本
     */
    private static final class Family {

        private final Meta template;

        private final List<RetrievedChunk> members = new ArrayList<>();

        private final Map<RetrievedChunk, Meta> metas = new HashMap<>();

        /**
         * 族内已确定的考生类型；空串表示标题里没写校内/社会，属于通用版
         */
        private String candidateType = "";

        private Family(Meta template) {
            this.template = template;
        }

        boolean accepts(Meta meta) {
            if (meta.core().isEmpty() || template.core().isEmpty()) {
                return false;
            }
            if (meta.core().length() < MIN_TITLE_LENGTH || template.core().length() < MIN_TITLE_LENGTH) {
                return false;
            }
            // 只有双方都标明了考生类型且不同，才判为两族：校内与社会考生是两套流程。
            // 通用版（标题里没写校内/社会）视为可被任一具体版取代。
            if (!candidateType.isEmpty() && !meta.candidateType().isEmpty()
                    && !candidateType.equals(meta.candidateType())) {
                return false;
            }
            // 长度差过大的一定不是同一份通知的历年版本，哪怕短标题是长标题的子序列
            if (Math.abs(meta.core().length() - template.core().length()) > MAX_TITLE_LEN_DIFF) {
                return false;
            }
            return similarity(template.core(), meta.core()) >= FAMILY_SIMILARITY;
        }

        void add(RetrievedChunk chunk, Meta meta) {
            members.add(chunk);
            metas.put(chunk, meta);
            if (candidateType.isEmpty() && !meta.candidateType().isEmpty()) {
                candidateType = meta.candidateType();
            }
        }

        /**
         * 把族内各块的年份汇总出去，供后续的时间衰减使用
         */
        void collectYears(Map<RetrievedChunk, Integer> years) {
            for (RetrievedChunk chunk : members) {
                years.put(chunk, metas.get(chunk).year());
            }
        }

        /**
         * 族内最高分，用于族间排序
         */
        double best(ToDoubleFunction<RetrievedChunk> scoreOf) {
            double max = Double.NEGATIVE_INFINITY;
            for (RetrievedChunk chunk : members) {
                max = Math.max(max, scoreOf.applyAsDouble(chunk));
            }
            return max;
        }

        /**
         * 该族是否包含指定文档，供链路追踪定位目标落在哪一族
         */
        boolean containsDoc(Long docId) {
            for (RetrievedChunk chunk : members) {
                if (Objects.equals(chunk.getDocumentId(), docId)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * 族内最新的发布年份，判断"淘汰"是否属于以新替旧时要用
         */
        Integer newestYear() {
            Integer newest = null;
            for (RetrievedChunk chunk : members) {
                Integer year = metas.get(chunk).year();
                if (year != null && (newest == null || year > newest)) {
                    newest = year;
                }
            }
            return newest;
        }

        /**
         * 只留下发布年份最新的那一版；同一篇文档的多个分块都保留。
         * <p>
         * 关键约束：折叠的对象是「不同文档的历年版本」，不是「同一文档的不同章节」。
         * 同一 {@code documentId} 的多个块是同一篇文档被切成多段（一个人一段、一章一节），
         * 它们本就该一起留下——问「现任校长是谁」时，含校长的那段和含副校长的几段同属
         * 《现任领导》，若按块数上限只留 2 段，含答案的那段就被当「旧版本」淘汰了。
         * 所以这里先按 documentId 归组：一个文档是一个「版本」，整组进留；
         * {@code MAX_BLOCKS_PER_FAMILY} 只用于限制历年版本之间保留几个最新版本。
         */
        List<RetrievedChunk> survivors(ToDoubleFunction<RetrievedChunk> scoreOf) {
            // 按 documentId 分组（取不到 id 的块各自成组），组内是该文档命中的全部块
            Map<Long, List<RetrievedChunk>> byDoc = new LinkedHashMap<>();
            for (RetrievedChunk chunk : members) {
                Long docId = chunk.getDocumentId() != null ? chunk.getDocumentId() : -chunk.getChunkId();
                byDoc.computeIfAbsent(docId, k -> new ArrayList<>()).add(chunk);
            }

            // 每个文档取组内最新年份（年份可能逐块不同，取最大代表这份文档的版本年份）
            Integer newest = null;
            Map<Long, Integer> docYear = new LinkedHashMap<>();
            for (Map.Entry<Long, List<RetrievedChunk>> entry : byDoc.entrySet()) {
                Integer docNewest = null;
                for (RetrievedChunk chunk : entry.getValue()) {
                    Integer year = metas.get(chunk).year();
                    if (year != null && (docNewest == null || year > docNewest)) {
                        docNewest = year;
                    }
                }
                docYear.put(entry.getKey(), docNewest);
                if (docNewest != null && (newest == null || docNewest > newest)) {
                    newest = docNewest;
                }
            }

            if (newest == null) {
                // 全族都解析不出年份，判断不出新旧，不能按年份淘汰。
                // 但「同标题」不等于「同版本」：教务处同一份《学籍管理规定》常被多个栏目各挂一次，
                // 抓取后就是 4 个文件名只差文章 id 的副本，标题和正文里都没有年份。
                // 若整族放行，topK 会被同一份文件的副本占满（实测「转专业」5 条里 4 条是同一份规定），
                // 别的文档连进上下文的机会都没有。按文档（版本）限数：成员已按排序分降序，
                // 取分数最高的若干个文档，每个文档自身的全部块都保留。
                List<RetrievedChunk> kept = new ArrayList<>();
                int docsKept = 0;
                for (List<RetrievedChunk> group : byDoc.values()) {
                    if (docsKept >= MAX_BLOCKS_PER_FAMILY) {
                        break;
                    }
                    kept.addAll(group);
                    docsKept++;
                }
                return kept.isEmpty() ? members : kept;
            }

            // 只保留「年份等于最新」的那个（或那几个）文档版本，且保留其全部块；
            // 版本数同样受 MAX_BLOCKS_PER_FAMILY 限制（防止多年份并列时全留）。
            List<RetrievedChunk> kept = new ArrayList<>();
            int versionsKept = 0;
            for (Map.Entry<Long, List<RetrievedChunk>> entry : byDoc.entrySet()) {
                if (versionsKept >= MAX_BLOCKS_PER_FAMILY) {
                    break;
                }
                Integer year = docYear.get(entry.getKey());
                // 族内已经能确定最新年份时，解析不出年份的版本一并淘汰：
                // 老通知常是转发件、标题里没有年份，留着重排会把它当成现行版本。
                if (year != null && year.equals(newest)) {
                    kept.addAll(entry.getValue());
                    versionsKept++;
                }
            }
            return kept.isEmpty() ? members : kept;
        }

        /**
         * LCS 占较短串的比例，对"中间插入限定词"的标题更宽容
         */
        private static double similarity(String a, String b) {
            int common = lcs(a, b);
            return (double) common / Math.min(a.length(), b.length());
        }

        private static int lcs(String a, String b) {
            int[] prev = new int[b.length() + 1];
            int[] curr = new int[b.length() + 1];
            for (int i = 1; i <= a.length(); i++) {
                for (int j = 1; j <= b.length(); j++) {
                    curr[j] = a.charAt(i - 1) == b.charAt(j - 1)
                            ? prev[j - 1] + 1
                            : Math.max(prev[j], curr[j - 1]);
                }
                int[] swap = prev;
                prev = curr;
                curr = swap;
                java.util.Arrays.fill(curr, 0);
            }
            return prev[b.length()];
        }
    }
}
