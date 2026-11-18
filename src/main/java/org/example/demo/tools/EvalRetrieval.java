package org.example.demo.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.example.demo.tools.ToolUtil.args;
import static org.example.demo.tools.ToolUtil.loadGold;
import static org.example.demo.tools.ToolUtil.post;
import static org.example.demo.tools.ToolUtil.sameFamily;
import static org.example.demo.tools.ToolUtil.text;
import static org.example.demo.tools.ToolUtil.writeJson;

/**
 * 检索质量评测：Hit@K / MRR / 多样性 / 耗时。
 * <p>
 * 测的是「检索有没有把正确文档排进前 K」，和生成质量解耦——
 * 只测「答案里有没有出现某关键词」的评测发现不了问题出在哪一环。
 * <p>
 * 匹配用归一化标题（直接复用 {@link org.example.demo.util.TemporalRanker#titleKey}）
 * 而不是 documentId：同一份《学籍管理规定》在库里有多份抓取副本，命中任一副本对用户来说都是答对了。
 * <p>
 * 用法（先 mvn -DskipTests compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt）：
 * <pre>
 * java -cp "target/classes;$(cat target/cp.txt)" org.example.demo.tools.EvalRetrieval --trace --tag v5
 * </pre>
 * 参数与旧 Python 版一致：--gold / --tag / --mode / --show-fail / --replay / --trace / --judge
 */
public final class EvalRetrieval {

    private static final String BASE = "http://127.0.0.1:8080";

    public static void main(String[] argv) throws Exception {
        Map<String, String> opt = args(argv);
        String goldPath = opt.getOrDefault("gold", "tools/_gold_set.jsonl");
        String tag = opt.get("tag");
        String mode = opt.get("mode");
        int showFail = Integer.parseInt(opt.getOrDefault("show-fail", "8"));
        String replay = opt.get("replay");
        boolean trace = opt.containsKey("trace");
        String judgePath = opt.get("judge");

        // 分层判定文件：{qid: SPECIFIC|GENERIC}，由 JudgeGold 产出，与检索结果无关
        ObjectNode judge = null;
        if (judgePath != null) {
            judge = (ObjectNode) ToolUtil.JSON.readTree(Files.readString(Path.of(judgePath), StandardCharsets.UTF_8));
        }

        if (replay != null) {
            ObjectNode saved = (ObjectNode) ToolUtil.JSON.readTree(
                    Files.readString(Path.of("tools/_eval_" + replay + ".json"), StandardCharsets.UTF_8));
            ArrayNode details = ToolUtil.JSON.createArrayNode();
            for (JsonNode row : saved.get("details")) {
                ObjectNode copy = ((ObjectNode) row).deepCopy();
                String target = org.example.demo.util.TemporalRanker.titleKey(text(row, "gold"));
                Set<String> keys = new LinkedHashSet<>();
                int rank = -1;
                for (JsonNode name : row.get("top")) {
                    String key = org.example.demo.util.TemporalRanker.titleKey(name.asText());
                    keys.add(key);
                    if (rank < 0 && sameFamily(target, key)) {
                        rank = keys.size();
                    }
                }
                if (rank > 0) {
                    copy.put("rank", rank);
                } else {
                    copy.putNull("rank");
                }
                copy.put("distinct", keys.size());
                details.add(copy);
            }
            report(details, showFail, null, replay, judge);
            return;
        }

        String token = post(BASE + "/api/auth/login",
                ToolUtil.JSON.createObjectNode().put("username", "admin").put("password", "123456"),
                null).get("data").get("token").asText();
        // 查询缓存默认开着：不清掉的话第二次跑同一份 gold set 会直接复用上次的检索结果，
        // 调参前后看起来一模一样。评测要的是真实链路耗时与排名，先清一次。
        post(BASE + "/api/knowledge/cache/clear", ToolUtil.JSON.createObjectNode(), token);

        List<ObjectNode> gold = loadGold(goldPath);
        System.out.printf("评测集 %d 条，模式 %s%n%n", gold.size(), mode == null ? "默认" : mode);

        ArrayNode details = ToolUtil.JSON.createArrayNode();
        for (ObjectNode row : gold) {
            String qid = text(row, "qid");
            String question = text(row, "question");
            String actualMode;
            List<String> names = new ArrayList<>();
            int costMs;
            Boolean refused = null;

            if (trace) {
                // trace 直接调 RetrievalService，不经过意图识别、改写和生成。
                // 测检索调参用它：单条快 4 倍，且排名不会被大模型输出长度之类的东西扰动。
                ObjectNode payload = ToolUtil.JSON.createObjectNode()
                        .put("question", question);
                if (mode != null) {
                    payload.put("mode", mode);
                }
                try {
                    JsonNode data = post(BASE + "/api/knowledge/trace", payload, token).get("data");
                    actualMode = data.get("reranked").asBoolean() ? "rerank" : "hybrid";
                    for (JsonNode item : data.get("final")) {
                        names.add(text(item, "documentName"));
                    }
                    costMs = ToolUtil.intOr(data, "costMs", 0);
                } catch (Exception exc) {
                    System.out.printf("  %-4s 调用失败 %s%n", qid, exc.getMessage());
                    continue;
                }
            } else {
                // 字段名必须是 retrievalMode。写成 mode 不会报错，Jackson 按未知字段静默丢弃，
                // 结果就是「消融实验」跑的其实是默认链路，两组数字一模一样——这种错最难发现。
                ObjectNode payload = ToolUtil.JSON.createObjectNode()
                        .put("question", question)
                        .put("sessionId", "eval-" + qid + "-" + System.currentTimeMillis());
                if (mode != null) {
                    payload.put("retrievalMode", mode);
                }
                try {
                    JsonNode data = post(BASE + "/api/chat/ask", payload, token).get("data");
                    actualMode = text(data, "retrievalMode");
                    for (JsonNode item : data.get("sources")) {
                        names.add(text(item, "documentName"));
                    }
                    costMs = ToolUtil.intOr(data, "retrieveCostMs", 0);
                    refused = data.has("refused") && !data.get("refused").isNull()
                            && data.get("refused").asBoolean();
                } catch (Exception exc) {
                    System.out.printf("  %-4s 调用失败 %s%n", qid, exc.getMessage());
                    continue;
                }
            }

            // 校验模式确实生效，别让参数名写错时的静默降级混进实验结果。
            // 只对「链路模式」校验：tsvector / position 是关键词通道的实现方式，
            // 不影响 reranked 取值，拿它去比会满屏误报。
            if (mode != null && List.of("vector", "hybrid", "rerank").contains(mode.toLowerCase())
                    && actualMode != null && !actualMode.equals(mode.toLowerCase())) {
                System.out.printf("  %-4s 模式未生效：请求 %s，实际 %s%n", qid, mode, actualMode);
            }

            String target = text(row, "title_key");
            int rank = -1;
            Set<String> keySet = new LinkedHashSet<>();
            for (String name : names) {
                String key = org.example.demo.util.TemporalRanker.titleKey(name);
                keySet.add(key);
                if (rank < 0 && sameFamily(target, key)) {
                    rank = keySet.size();
                }
            }

            ObjectNode detail = ToolUtil.JSON.createObjectNode();
            detail.put("qid", qid).put("question", question).put("gold", text(row, "doc_name"));
            if (rank > 0) {
                detail.put("rank", rank);
            } else {
                detail.putNull("rank");
            }
            ArrayNode top = detail.putArray("top");
            names.forEach(top::add);
            detail.put("distinct", keySet.size()).put("n_sources", names.size());
            if (refused != null) {
                detail.put("refused", refused);
            }
            detail.put("cost_ms", costMs);
            details.add(detail);

            String mark = rank == 1 ? "OK " : (rank > 0 ? "top" + rank : "MISS");
            System.out.printf("  %-4s %-6s %s%n", qid, mark, question);
        }

        if (details.isEmpty()) {
            System.out.println("没有有效样本");
            return;
        }
        report(details, showFail, tag, null, judge);
    }

    private static void report(ArrayNode details, int showFail, String tag, String replayTag, ObjectNode judge) {
        int total = details.size();
        int hit1 = 0, hit3 = 0, hit5 = 0;
        double mrrSum = 0;
        double distinctSum = 0;
        List<Integer> costs = new ArrayList<>();
        for (JsonNode row : details) {
            int rank = row.get("rank").isNull() ? 0 : row.get("rank").asInt();
            if (rank == 1) hit1++;
            if (rank >= 1 && rank <= 3) hit3++;
            if (rank >= 1 && rank <= 5) hit5++;
            if (rank >= 1) mrrSum += 1.0 / rank;
            distinctSum += row.get("distinct").asInt();
            if (row.get("cost_ms").asInt() > 0) costs.add(row.get("cost_ms").asInt());
        }
        double mrr = mrrSum / total;

        System.out.println("\n" + "=".repeat(56));
        System.out.printf("样本 %d 条%s%n", total, replayTag != null ? "（离线重算：" + replayTag + "）" : "");
        System.out.printf("Hit@1 %.1f%%   Hit@3 %.1f%%   Hit@5 %.1f%%%n",
                hit1 * 100.0 / total, hit3 * 100.0 / total, hit5 * 100.0 / total);
        System.out.printf("MRR   %.3f%n", mrr);
        System.out.printf("top5 平均不同文档数 %.2f%n", distinctSum / total);
        if (!costs.isEmpty()) {
            List<Integer> sorted = new ArrayList<>(costs);
            sorted.sort(Integer::compareTo);
            System.out.printf("检索耗时 平均 %d ms / 中位 %d ms%n",
                    costs.stream().mapToInt(Integer::intValue).sum() / costs.size(),
                    sorted.get(sorted.size() / 2));
        }
        System.out.println("=".repeat(56));

        if (judge != null) {
            printTiers(details, judge);
        }

        List<JsonNode> fails = new ArrayList<>();
        for (JsonNode row : details) {
            if (row.get("rank").isNull()) fails.add(row);
        }
        if (!fails.isEmpty() && showFail > 0) {
            System.out.println("\n未命中样例（gold 完全没进 top5）：");
            for (int i = 0; i < Math.min(showFail, fails.size()); i++) {
                JsonNode d = fails.get(i);
                System.out.printf("  %s %s%n", text(d, "qid"), text(d, "question"));
                System.out.printf("     gold : %s%n", cut(text(d, "gold"), 64));
                for (int j = 0; j < Math.min(3, d.get("top").size()); j++) {
                    System.out.printf("     命中 : %s%n", cut(d.get("top").get(j).asText(), 64));
                }
            }
        }

        if (tag != null) {
            try {
                ObjectNode out = ToolUtil.JSON.createObjectNode();
                ObjectNode summary = out.putObject("summary");
                summary.put("n", total).put("hit1", hit1).put("hit3", hit3).put("hit5", hit5);
                summary.put("mrr", Math.round(mrr * 10000.0) / 10000.0);
                summary.put("distinct", Math.round(distinctSum / total * 1000.0) / 1000.0);
                summary.put("avg_cost_ms", costs.isEmpty() ? 0
                        : costs.stream().mapToInt(Integer::intValue).sum() / costs.size());
                out.set("details", details);
                Path outPath = Path.of("tools/_eval_" + tag + ".json");
                writeJson(outPath, out);
                System.out.printf("%n结果已写入 %s%n", outPath);
            } catch (Exception e) {
                System.out.println("写结果失败: " + e.getMessage());
            }
        }
    }

    /**
     * 按「问题本身是否自带指向性」分层看指标。
     * 起因：不带限定的问句（「投标截止时间是什么时候？」）在几十份招标公告里都有答案，
     * 金标只认其中一份，混在总数里会把真实进步压平。
     */
    private static void printTiers(ArrayNode details, ObjectNode judge) {
        Map<String, List<JsonNode>> buckets = new java.util.LinkedHashMap<>();
        buckets.put("SPECIFIC", new ArrayList<>());
        buckets.put("GENERIC", new ArrayList<>());
        buckets.put("未判", new ArrayList<>());
        for (JsonNode row : details) {
            String verdict = text(judge, text(row, "qid"));
            buckets.get(verdict != null && buckets.containsKey(verdict) ? verdict : "未判").add(row);
        }
        System.out.println("按「问题指向性」分层（JudgeGold 判定，与检索结果无关）：");
        for (Map.Entry<String, List<JsonNode>> entry : buckets.entrySet()) {
            List<JsonNode> rows = entry.getValue();
            if (rows.isEmpty()) continue;
            int size = rows.size();
            int h1 = 0, h3 = 0, h5 = 0;
            double mrrSum = 0;
            for (JsonNode row : rows) {
                int rank = row.get("rank").isNull() ? 0 : row.get("rank").asInt();
                if (rank == 1) h1++;
                if (rank >= 1 && rank <= 3) h3++;
                if (rank >= 1 && rank <= 5) h5++;
                if (rank >= 1) mrrSum += 1.0 / rank;
            }
            System.out.printf("  %-9s n=%3d  Hit@1 %5.1f%%  Hit@3 %5.1f%%  Hit@5 %5.1f%%  MRR %.3f%n",
                    entry.getKey(), size, 100.0 * h1 / size, 100.0 * h3 / size, 100.0 * h5 / size, mrrSum / size);
        }
        System.out.println("=".repeat(56));
    }

    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max);
    }

    private EvalRetrieval() {
    }
}
