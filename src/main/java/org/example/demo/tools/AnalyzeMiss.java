package org.example.demo.tools;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.example.demo.tools.ToolUtil.JSON;
import static org.example.demo.tools.ToolUtil.text;

/**
 * 对未命中的评测样本做「这个金标到底可不可判」的检查。
 * <p>
 * 思路：把问题切成两字窗口当作词，分别统计这些词在 gold 与 top1 正文里的覆盖率。
 * 如果 top1 的覆盖率不比 gold 低，说明换一个同样合理的文档也能回答这句话，
 * 问题本身缺了「指的是哪一份」的限定——这类样本再调检索也调不动。
 * <p>
 * 用法：java -cp ... org.example.demo.tools.AnalyzeMiss v4_tsv_clean 12
 */
public final class AnalyzeMiss {

    /** 连续汉字/字母数字串上取 k 字窗口，去掉纯标点 */
    private static Set<String> grams(String text, int k) {
        Set<String> words = new HashSet<>();
        if (text == null) return words;
        Matcher matcher = Pattern.compile("[\\u4e00-\\u9fa5A-Za-z0-9]+").matcher(text);
        while (matcher.find()) {
            String run = matcher.group();
            if (run.length() <= k) {
                words.add(run);
                continue;
            }
            for (int i = 0; i + k <= run.length(); i++) {
                words.add(run.substring(i, i + k));
            }
        }
        return words;
    }

    public static void main(String[] argv) throws Exception {
        String tag = argv.length > 0 ? argv[0] : "v4_tsv_clean";
        int limit = argv.length > 1 ? Integer.parseInt(argv[1]) : 12;

        JsonNode data = JSON.readTree(Files.readString(Path.of("tools/_eval_" + tag + ".json"), StandardCharsets.UTF_8));
        List<JsonNode> miss = new ArrayList<>();
        for (JsonNode row : data.get("details")) {
            if (row.get("rank").isNull() && miss.size() < limit) miss.add(row);
        }

        // JDBC 直连：正文里有换行制表符也没关系，直接拿到字符串，不再有 psql 按行撕碎输出的坑
        Map<String, String> content = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        for (JsonNode row : miss) {
            names.add(text(row, "gold"));
            if (row.get("top").size() > 0) names.add(row.get("top").get(0).asText());
        }
        names.removeIf(n -> n == null || n.isEmpty());
        String placeholders = String.join(",", java.util.Collections.nCopies(names.size(), "?"));
        String sql = """
                select d.filename,
                       regexp_replace(left(string_agg(c.content, ' ' order by c.id), 60000), '[\\r\\n\\t]+', ' ', 'g')
                from documents d join document_chunks c on c.document_id = d.id
                where d.filename in (%s) and d.deleted = 0
                group by d.filename
                """.formatted(placeholders);
        try (Connection conn = ToolUtil.db(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            int i = 1;
            for (String name : names) stmt.setString(i++, name);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) content.put(rs.getString(1), rs.getString(2));
            }
        }
        long missing = names.stream().filter(n -> !content.containsKey(n)).count();
        if (missing > 0) System.out.printf("正文没取到的文档 %d 个%n", missing);

        System.out.printf("%-5s %-4s %-5s %-5s  %s%n", "qid", "gold", "top1", "判定", "问题");
        int ambiguous = 0;
        for (JsonNode row : miss) {
            Set<String> terms = grams(text(row, "question"), 2);
            String gold = content.getOrDefault(text(row, "gold"), "");
            String top1 = row.get("top").size() > 0 ? content.getOrDefault(row.get("top").get(0).asText(), "") : "";
            double covGold = terms.stream().filter(gold::contains).count() / (double) Math.max(terms.size(), 1);
            double covTop1 = terms.stream().filter(top1::contains).count() / (double) Math.max(terms.size(), 1);
            boolean undecidable = covTop1 >= covGold - 0.05;
            if (undecidable) ambiguous++;
            System.out.printf("%-5s %-4.2f %-5.2f %-5s  %s%n", text(row, "qid"), covGold, covTop1,
                    undecidable ? "不可判" : "真错", text(row, "question"));
            System.out.printf("      gold %s%n", cut(text(row, "gold"), 60));
            System.out.printf("      top1 %s%n", row.get("top").size() > 0 ? cut(row.get("top").get(0).asText(), 60) : "-");
        }
        System.out.printf("%n抽样 %d 条：%d 条 top1 覆盖率不低于 gold（问题本身没有区分度），%d 条 gold 更贴合%n",
                miss.size(), ambiguous, miss.size() - ambiguous);
    }

    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max);
    }

    private AnalyzeMiss() {
    }
}
