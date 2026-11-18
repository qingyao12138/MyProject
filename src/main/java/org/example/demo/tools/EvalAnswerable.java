package org.example.demo.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.example.demo.tools.ToolUtil.JSON;
import static org.example.demo.tools.ToolUtil.args;
import static org.example.demo.tools.ToolUtil.loadGold;
import static org.example.demo.tools.ToolUtil.post;
import static org.example.demo.tools.ToolUtil.text;
import static org.example.demo.tools.ToolUtil.writeJson;

/**
 * 语义级评测：判断检索返回的资料里到底有没有能回答问题的内容。
 * <p>
 * 为什么还要这一个工具：EvalRetrieval 用「返回的文档标题是否与 gold 同标题」判命中，
 * 这对校园办事问答并不成立——「获取招标文件的时间是什么时候」在库里有几十份招标公告
 * 都能回答，绑定其中一份做 gold，系统返回另一份就是「错」，但用户其实拿到了正确答案。
 * 真正的判据是「这段资料能不能回答问题」，只能让模型读一遍。
 * 代价是每条要一次模型调用，所以只在本机跑、只做抽样评测。
 * <p>
 * 用法：java -cp ... org.example.demo.tools.EvalAnswerable --gold tools/_gold_v2.jsonl --tag g2
 */
public final class EvalAnswerable {

    private static final String BASE = "http://127.0.0.1:8080";
    private static final String OLLAMA = "http://127.0.0.1:11434/api/generate";
    private static final String MODEL = "qwen2.5:7b";

    private static final String PROMPT = """
            下面是一个学生的问题，和检索系统返回的三段资料。请判断这些资料里有没有能**直接回答**问题的内容。

            判断标准：
            - 「能回答」指资料里明确写了答案（数字、条件、地点、流程、时间等），学生看完就能照做；
            - 只是提到相关主题、但没给出答案的，算「不能回答」；
            - 讲的是同类事项、但不是问题所指的那一件的，算「不能回答」
              （例如问某个项目的截止时间，资料写的是另一个项目的时间）。

            问题：%s

            资料1：%s

            资料2：%s

            资料3：%s

            只输出两行，不要任何多余文字：
            第一行：ANSWERABLE=<0/1/2/3>  能回答时填资料序号，都不能回答填 0
            第二行：REASON=<不超过 30 字>""";

    /**
     * 送进判官的资料必须与生成链路真正送进模型的量一致，否则测的是一份模型看不到的资料。
     * <p>
     * 这里镜像 RagServiceImpl 的两条规则，改那边时必须同步改这边：
     * <ul>
     * <li>按名次分配总预算 {@code rag.window.total-chars}（2600）：权重 1.6/1.3/1.05，
     *     三条来源各得约 1053/856/691 字；</li>
     * <li>超额截断：命中位置已知时以命中句为中心取窗，否则保留头 2/3 + 尾 1/3。</li>
     * </ul>
     * 历史教训：先是按 400 字子块截 700（答案在 754 字处被切掉，父子块可答率凭空少 14 个点），
     * 又按统一 1200 截（名次 3 实际只有 691 字，判官看到的内容比模型多）。
     */
    private static final int TOTAL_BUDGET = 2600;
    private static final double[] RANK_WEIGHTS = {1.6, 1.3, 1.05, 0.85, 0.7};

    /** 按名次算单条预算，镜像 RagServiceImpl.budgetsByRank */
    private static int budgetByRank(int rank, int count) {
        if (rank >= RANK_WEIGHTS.length) {
            rank = RANK_WEIGHTS.length - 1;
        }
        double sum = 0;
        for (int i = 0; i < count; i++) {
            sum += RANK_WEIGHTS[Math.min(i, RANK_WEIGHTS.length - 1)];
        }
        return (int) (TOTAL_BUDGET * RANK_WEIGHTS[rank] / sum);
    }

    /**
     * 还原模型真正看到的资料正文：按名次预算截断，命中位置已知时以命中句为中心。
     * 镜像 RagServiceImpl.truncate，改那边时必须同步改这边。
     */
    private static String modelView(String content, int rank, int count, Integer hitOffset) {
        if (content == null) {
            return "";
        }
        int limit = budgetByRank(rank, count);
        if (content.length() <= limit) {
            return content;
        }
        if (hitOffset != null && hitOffset > 0 && hitOffset < content.length()) {
            int start = Math.max(0, hitOffset - limit / 2);
            int end = Math.min(content.length(), start + limit);
            start = Math.max(0, end - limit);
            StringBuilder w = new StringBuilder();
            if (start > 0) w.append("……");
            w.append(content, start, end);
            if (end < content.length()) w.append("……");
            return w.toString();
        }
        int head = limit * 2 / 3;
        int tail = Math.max(limit - head - 3, 0);
        if (tail == 0) {
            return content.substring(0, head) + "…";
        }
        return content.substring(0, head) + "\n……\n" + content.substring(content.length() - tail);
    }

    private static final Pattern ANSWERABLE = Pattern.compile("ANSWERABLE\\s*=\\s*([0-3])");    private static final Pattern REASON = Pattern.compile("REASON\\s*=\\s*(.+)");

    /** 返回 [资料序号（0=都不能回答，-1=解析失败），理由] */
    private static String[] judge(String question, List<String> contents) {
        List<String> padded = new ArrayList<>(contents);
        while (padded.size() < 3) padded.add("（无）");
        String prompt = String.format(PROMPT,
                question, padded.get(0), padded.get(1), padded.get(2));
        ObjectNode payload = JSON.createObjectNode()
                .put("model", MODEL).put("prompt", prompt).put("stream", false);
        payload.putObject("options").put("temperature", 0).put("num_predict", 80);
        String body = post(OLLAMA, payload, null, 300).path("response").asText("");
        Matcher m = ANSWERABLE.matcher(body);
        int index = m.find() ? Integer.parseInt(m.group(1)) : -1;
        String reason = "";
        Matcher r = REASON.matcher(body);
        if (r.find()) reason = cut(r.group(1).trim(), 40);
        return new String[]{String.valueOf(index), reason};
    }

    public static void main(String[] argv) throws Exception {
        Map<String, String> opt = args(argv);
        String goldPath = opt.getOrDefault("gold", "tools/_gold_v2.jsonl");
        String tag = opt.getOrDefault("tag", "ans");
        int limit = Integer.parseInt(opt.getOrDefault("limit", "0"));

        List<ObjectNode> gold = loadGold(goldPath);
        if (limit > 0 && gold.size() > limit) gold = gold.subList(0, limit);

        String token = post(BASE + "/api/auth/login",
                JSON.createObjectNode().put("username", "admin").put("password", "123456"),
                null).get("data").get("token").asText();
        // 清一次查询缓存，保证这一轮拿到的是真实检索结果而不是上一次的复用
        post(BASE + "/api/knowledge/cache/clear", JSON.createObjectNode(), token);

        ArrayNode rows = JSON.createArrayNode();
        for (ObjectNode item : gold) {
            ObjectNode payload = JSON.createObjectNode()
                    .put("question", text(item, "question"))
                    .put("sessionId", "ans-" + text(item, "qid"));
            JsonNode data = post(BASE + "/api/chat/ask", payload, token).get("data");
            List<String> contents = new ArrayList<>();
            List<Integer> hitOffsets = new ArrayList<>();
            List<String> names = new ArrayList<>();
            int sourceCount = Math.min(3, data.path("sources").size());
            for (int i = 0; i < sourceCount; i++) {
                JsonNode s = data.get("sources").get(i);
                contents.add(s.path("content").asText(""));
                hitOffsets.add(s.hasNonNull("hitOffset") ? s.get("hitOffset").asInt() : null);
                names.add(text(s, "documentName"));
            }
            // 判官看到的资料必须是生成链路真正送进模型的正文：按名次预算截断，
            // 命中位置已知时以命中句为中心。判官看多了或看少了，结论都会失真
            List<String> views = new ArrayList<>();
            for (int i = 0; i < contents.size(); i++) {
                views.add(modelView(contents.get(i), i, contents.size(), hitOffsets.get(i)));
            }
            String[] verdict = judge(text(item, "question"), views);
            int index = Integer.parseInt(verdict[0]);

            ObjectNode row = JSON.createObjectNode();
            row.put("qid", text(item, "qid")).put("question", text(item, "question"))
                    .put("gold", text(item, "doc_name")).put("answerable_at", index)
                    .put("reason", verdict[1]).put("refused",
                            data.has("refused") && data.get("refused").asBoolean())
                    .put("cost_ms", data.path("retrieveCostMs").asInt());
            ArrayNode sourceNames = row.putArray("sources");
            names.forEach(sourceNames::add);
            rows.add(row);

            String mark = index > 0 ? "可答(资料" + index + ")" : index == 0 ? "不可答" : "解析失败";
            System.out.printf("%-4s %-30s %s%n", text(item, "qid"), cut(text(item, "question"), 30), mark);
            if (index == 0) System.out.println("      理由：" + verdict[1]);
        }

        int total = rows.size();
        long ok = 0, failed = 0;
        long costSum = 0;
        int costN = 0;
        for (JsonNode row : rows) {
            if (row.get("answerable_at").asInt() > 0) ok++;
            if (row.get("answerable_at").asInt() < 0) failed++;
            if (row.get("cost_ms").asInt() > 0) { costSum += row.get("cost_ms").asInt(); costN++; }
        }
        System.out.println("\n" + "=".repeat(56));
        System.out.printf("Answerable@3 %d/%d = %.1f%%（解析失败 %d 条）%n", ok, total,
                ok * 100.0 / Math.max(total, 1), failed);
        if (costN > 0) System.out.printf("平均检索 %d ms%n", costSum / costN);

        Path out = Path.of("tools/_ans_" + tag + ".json");
        writeJson(out, rows);
        System.out.println("结果已写入 " + out);
    }

    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max);
    }

    private EvalAnswerable() {
    }
}
