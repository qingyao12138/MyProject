package org.example.demo.util;

import com.huaban.analysis.jieba.JiebaSegmenter;
import com.huaban.analysis.jieba.SegToken;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 中文分词封装。
 * <p>
 * 基于 jieba 搜索引擎模式切词，再剔除单字、疑问词与无信息虚词，
 * 供混合检索的关键词通道与重排使用。
 */
@Component
public class ChineseTokenizer {

    /**
     * 只保留汉字、字母、数字，其余标点统一替换为分隔符
     */
    private static final Pattern NOISE = Pattern.compile("[^\\u4e00-\\u9fa5a-zA-Z0-9]");

    /**
     * 疑问词与虚词，这些词在知识库里几乎必然出现，参与打分只会引入噪声
     */
    private static final Set<String> STOP_WORDS = Set.of(
            "的", "了", "是", "在", "我", "有", "和", "就", "不", "人", "都", "上", "也", "很",
            "到", "说", "要", "去", "你", "会", "着", "看", "好", "这", "那", "它", "他", "她",
            "这个", "那个", "这些", "哪些", "哪个", "什么", "怎么", "怎样", "如何", "为何", "为什么",
            "多少", "几个", "多久", "吗", "呢", "吧", "啊", "呀", "请问", "请教", "可以", "需要",
            "能否", "能不能", "是否", "是不是", "以及", "还有", "关于", "对于", "我们", "他们",
            "她们", "一下", "一些", "现在", "时候", "应该", "一般", "具体", "相关", "情况", "办理",
            "规定", "方法", "流程", "问题", "如果", "但是", "然后", "所以", "因为", "而且"
    );

    /**
     * 词项数量上限，过多会把短查询的覆盖率拉得很低
     */
    private static final int MAX_TERMS = 12;

    private final JiebaSegmenter segmenter = new JiebaSegmenter();

    /**
     * 切词并去重，长词优先，被长词包含的短词会被丢弃
     */
    public List<String> terms(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String cleaned = NOISE.matcher(text).replaceAll(" ");

        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        for (SegToken token : segmenter.process(cleaned, JiebaSegmenter.SegMode.SEARCH)) {
            String word = token.word.trim().toLowerCase();
            if (word.length() < 2 || STOP_WORDS.contains(word) || isDigits(word)) {
                continue;
            }
            tokens.add(word);
        }

        // 长词优先，短词若只是长词的一部分就没有独立信息量
        List<String> sorted = new ArrayList<>(tokens);
        sorted.sort(Comparator.comparingInt(String::length).reversed());

        List<String> kept = new ArrayList<>();
        for (String word : sorted) {
            boolean covered = kept.stream().anyMatch(longer -> longer.contains(word));
            if (!covered) {
                kept.add(word);
            }
        }

        // 恢复原有语序，便于重排阶段判断相邻词共现
        List<String> ordered = new ArrayList<>();
        for (String token : tokens) {
            if (kept.contains(token)) {
                ordered.add(token);
            }
        }
        return ordered.size() > MAX_TERMS ? ordered.subList(0, MAX_TERMS) : ordered;
    }

    private boolean isDigits(String word) {
        return word.chars().allMatch(Character::isDigit);
    }

    /**
     * 索引侧切词：把正文变成能直接喂给 {@code to_tsvector('simple', ?)} 的空格串。
     * <p>
     * 和 {@link #terms} 的区别不只是少了停用词过滤，更重要的是切词模式：
     * <ul>
     *   <li><b>索引侧用 {@code SegMode.INDEX}</b>。这个库（jieba-analysis 1.0.2）的模式命名
     *       和直觉相反，实测 INDEX 比 SEARCH 粒度更细、会为长词额外产出子词：
     *       「补办校园卡需要带什么材料」INDEX 切 7 个词（补办 / 校园 / 校园卡 / …），
     *       SEARCH 只切 6 个（补办 / 校园卡 / …），SEARCH 的结果与精确模式一致。
     *       选细粒度是为了让「校园」「奖学」这类短词也能命中长词所在的段落；
     *       代价只是索引变大（9.8 万块实测 40MB），查询是 GIN 定位，不受 lexeme 数量影响。</li>
     *   <li><b>查询侧照旧用 SEARCH 抽词，再统一加 {@code :*} 前缀</b>。
     *       因为库里未必存在同样切法的词，前缀匹配让「申请」同时命中「申请」和「申请表」。</li>
     *   <li><b>不过滤停用词</b>。停用词表是为「从问题里抽关键词」准备的，
     *       正文里的「办理」「规定」是实词，删掉会让「怎么办……」这类问题彻底失去线索。</li>
     * </ul>
     *
     * @return 空格分隔的词串；入参为空时返回空串
     */
    public String indexText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String cleaned = NOISE.matcher(text).replaceAll(" ");
        LinkedHashSet<String> words = new LinkedHashSet<>();
        for (SegToken token : segmenter.process(cleaned, JiebaSegmenter.SegMode.INDEX)) {
            String word = token.word.trim().toLowerCase();
            if (word.isEmpty()) {
                continue;
            }
            // 单字只丢汉字的：中文单字（的、了、卡）几乎不携带区分度，却会让每块的 lexeme 翻倍；
            // 单个字母（a、x）和数字（8、20）是型号/序号的组成部分，必须留。
            // 注意不能用 Character.isLetter 判——汉字在 Java 里也算 letter，那样连「卡」都留下了。
            if (word.length() == 1 && isCjk(word.charAt(0))) {
                continue;
            }
            words.add(word);
        }
        return String.join(" ", words);
    }

    private boolean isCjk(char ch) {
        return ch >= '\u4e00' && ch <= '\u9fff';
    }

    /**
     * 把查询词拼成 tsquery 文本，每个词都带上前缀匹配。
     * <p>
     * jieba 在查询侧用搜索引擎模式会给出「申请 / 申请表」这类并列的粒度，
     * 但库里未必存在同样切法的词，所以统一按前缀匹配：
     * {@code 申请:*} 既能命中独立的「申请」，也能命中索引里的「申请表」。
     * <p>
     * 用 {@code &} 而不是 {@code |}：这些词是从同一句问题里切出来的，
     * 同时出现才说明这段在讲同一件事；改成 OR 会让只命中一个虚词的段落也进候选。
     */
    public String toTsQuery(List<String> terms) {
        return toTsQuery(terms, false);
    }

    /**
     * @param any true 时用 {@code |} 连接（命中任意一个词即可），false 时用 {@code &}（必须全部命中）
     */
    public String toTsQuery(List<String> terms, boolean any) {
        if (terms == null || terms.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (String term : terms) {
            String word = term == null ? "" : term.trim().toLowerCase();
            if (word.isEmpty()) {
                continue;
            }
            // tsquery 语法字符必须转义，否则一个含 & 的词会让整条 SQL 报错
            String escaped = word.replaceAll("([&|!:'()\\\\ ])", "\\\\$1");
            parts.add(escaped + ":*");
        }
        return String.join(any ? " | " : " & ", parts);
    }
}
