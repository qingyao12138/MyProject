package org.example.demo.util;

import org.example.demo.vo.CitationReport;
import org.example.demo.vo.SourceVO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 引用校验：检查大模型的答案有没有依据。
 * <p>
 * 只做规则校验，不额外调用模型——一次 LLM 复核会让首字延迟翻倍，
 * 而这里要抓的问题（编号编错、数字凭空生成）用规则就能覆盖大部分。
 * <p>
 * 校验对象限定在"含数字的句子"：数字是最容易验证也最容易出错的事实，
 * 而"请咨询所在学院"这类句子本来就没有可核对的依据，强行要求引用只会产生噪声。
 */
@Component
public class CitationVerifier {

    /**
     * 答案中的引用标记，形如 [1]、[2][3]
     */
    private static final Pattern REF = Pattern.compile("\\[(\\d{1,2})]");

    /**
     * 事实性数字：整数、小数、时间（8:00）、金额（20元 里的 20）
     */
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.:：]\\d+)?");

    /**
     * 句末标点后面紧跟的引用标记，用于把它挪到标点之前
     */
    private static final Pattern REF_AFTER_PUNCT =
            Pattern.compile("([。！？!?；;])[ \\t\\u3000\\r\\n]*((?:\\[\\d{1,2}])+)");

    /**
     * 答案里的时效标注，形如「（2026年通知）」「（2025年公告）」
     * <p>
     * 提示词要求模型在逐年变化的信息后面写明依据年份，这是答案自己加的元信息，
     * 不是资料里的事实。不剔除的话它会被当成「含数字 2026 却没有引用的句子」，
     * 每次回答都会报一条假警。
     */
    private static final Pattern TIMELINESS_NOTE =
            Pattern.compile("[（(]\\s*\\d{4}\\s*年[^）)]{0,12}[）)]");

    private static final int SNIPPET_LIMIT = 42;

    /**
     * 标出每段资料在答案里第一次被引用的先后次序。
     * <p>
     * 只写 {@code citeOrder} 字段，不动 sources 的顺序：数组下标就是答案里 [n] 的来源，
     * 一旦按引用次序重排，所有引用都会指向错误的文档。展示顺序交给前端按字段排。
     */
    public void markCiteOrder(String answer, List<SourceVO> sources) {
        if (sources == null || sources.isEmpty()) {
            return;
        }
        sources.forEach(source -> source.setCiteOrder(null));
        if (answer == null || answer.isBlank()) {
            return;
        }

        int order = 0;
        Matcher matcher = REF.matcher(answer);
        while (matcher.find()) {
            int ref = Integer.parseInt(matcher.group(1));
            // 越界编号不参与排序，交给 verify() 记为 dangling
            if (ref < 1 || ref > sources.size()) {
                continue;
            }
            SourceVO source = sources.get(ref - 1);
            if (source.getCiteOrder() == null) {
                source.setCiteOrder(++order);
            }
        }
    }

    public CitationReport verify(String answer, List<SourceVO> sources) {
        CitationReport report = new CitationReport();
        report.setDanglingRefs(new ArrayList<>());
        report.setUnsupported(new ArrayList<>());
        report.setCheckedSentences(0);

        if (answer == null || answer.isBlank() || sources == null || sources.isEmpty()) {
            report.setGrounded(true);
            report.setCoverage(1.0);
            return report;
        }

        int checked = 0;
        int passed = 0;
        Set<Integer> dangling = new LinkedHashSet<>();

        // 模型习惯把引用标在句号之后：「…法定节假日另行通知。[1]」。
        // 切句是按句末标点做的，标记会落到下一句并被当成过短片段丢掉，
        // 结果整句被判成「未标注引用」，coverage 直接掉到 0——而答案其实标了。
        // 这里先把标记挪到标点前面，切句和取 refs 就都能看见了。
        String normalized = REF_AFTER_PUNCT.matcher(answer).replaceAll("$2$1");
        // 「（2026年通知）」这类时效标注不是资料事实，校验前剔掉，
        // 否则每次时效类回答都会因为「2026 在原文里找不到」被判成未支撑
        normalized = TIMELINESS_NOTE.matcher(normalized).replaceAll("");

        for (String sentence : splitSentences(normalized)) {
            // 先摘掉引用标记，否则 [1] 里的 1 会被当成事实数字去原文里找
            String body = REF.matcher(sentence).replaceAll("");
            List<String> numbers = numbersOf(body);
            if (numbers.isEmpty()) {
                continue;
            }
            checked++;

            Set<Integer> refs = refsOf(sentence);
            if (refs.isEmpty()) {
                report.getUnsupported().add(snippet(sentence) + "（未标注引用）");
                continue;
            }

            StringBuilder evidence = new StringBuilder();
            for (int ref : refs) {
                if (ref < 1 || ref > sources.size()) {
                    dangling.add(ref);
                } else {
                    String content = sources.get(ref - 1).getContent();
                    evidence.append(content == null ? "" : content).append('\n');
                }
            }
            if (evidence.isEmpty()) {
                report.getUnsupported().add(snippet(sentence) + "（引用编号不存在）");
                continue;
            }

            String missing = firstMissingNumber(numbers, evidence.toString());
            if (missing == null) {
                passed++;
            } else {
                report.getUnsupported().add(snippet(sentence) + "（原文无 " + missing + "）");
            }
        }

        report.setDanglingRefs(new ArrayList<>(dangling));
        report.setCheckedSentences(checked);
        report.setCoverage(checked == 0 ? 1.0 : round((double) passed / checked));
        report.setGrounded(dangling.isEmpty() && report.getUnsupported().isEmpty());
        return report;
    }

    /**
     * 按句末标点与换行切句，序号行（"1. xxx"）保留在句内
     */
    private List<String> splitSentences(String answer) {
        List<String> sentences = new ArrayList<>();
        for (String line : answer.split("\\n+")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            for (String part : trimmed.split("(?<=[。！？!?；;])")) {
                String sentence = part.trim();
                if (sentence.length() >= 4) {
                    sentences.add(sentence);
                }
            }
        }
        return sentences;
    }

    private Set<Integer> refsOf(String sentence) {
        Set<Integer> refs = new LinkedHashSet<>();
        Matcher matcher = REF.matcher(sentence);
        while (matcher.find()) {
            refs.add(Integer.parseInt(matcher.group(1)));
        }
        return refs;
    }

    /**
     * 抽取句子里的数字，跳过列表序号（行首的 "1." "2、"）
     */
    private List<String> numbersOf(String sentence) {
        List<String> numbers = new ArrayList<>();
        Matcher matcher = NUMBER.matcher(sentence);
        while (matcher.find()) {
            String value = matcher.group();
            int start = matcher.start();
            boolean atLineStart = start == 0;
            boolean followedByDot = matcher.end() < sentence.length()
                    && (sentence.charAt(matcher.end()) == '.' || sentence.charAt(matcher.end()) == '、');
            // "1. 到学生服务中心" 这类是步骤序号，不是事实
            if (atLineStart && followedByDot) {
                continue;
            }
            numbers.add(value);
        }
        return numbers;
    }

    private String firstMissingNumber(List<String> numbers, String evidence) {
        String text = normalize(evidence);
        for (String number : numbers) {
            if (!text.contains(normalize(number))) {
                return number;
            }
        }
        return null;
    }

    /**
     * 去掉全角半角差异与千分位，避免 "1,000" 与 "1000" 对不上
     */
    private String normalize(String text) {
        return text.replace(",", "")
                .replace("，", "")
                .replace("：", ":")
                .replace(" ", "")
                .toLowerCase();
    }

    private String snippet(String sentence) {
        return sentence.length() <= SNIPPET_LIMIT
                ? sentence
                : sentence.substring(0, SNIPPET_LIMIT) + "…";
    }

    private double round(double value) {
        return Math.round(value * 1000) / 1000d;
    }
}
