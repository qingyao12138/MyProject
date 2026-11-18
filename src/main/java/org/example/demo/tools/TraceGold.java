package org.example.demo.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.example.demo.tools.ToolUtil.JSON;
import static org.example.demo.tools.ToolUtil.args;
import static org.example.demo.tools.ToolUtil.loadGold;
import static org.example.demo.tools.ToolUtil.post;
import static org.example.demo.tools.ToolUtil.sameFamily;
import static org.example.demo.tools.ToolUtil.text;
import static org.example.demo.tools.ToolUtil.writeJson;

/**
 * 对 gold set 逐条做链路追踪，定位目标文档死在检索的哪一步。
 * <p>
 * 用法：
 * <pre>
 * java -cp ... org.example.demo.tools.TraceGold                 # 只追评测里未命中的
 * java -cp ... org.example.demo.tools.TraceGold --all           # 全部追一遍
 * java -cp ... org.example.demo.tools.TraceGold --qids G001,G005
 * </pre>
 */
public final class TraceGold {

    private static final String BASE = "http://127.0.0.1:8080";

    public static void main(String[] argv) throws Exception {
        Map<String, String> opt = args(argv);
        String goldPath = opt.getOrDefault("gold", "tools/_gold_set.jsonl");
        String evalPath = opt.getOrDefault("eval", "tools/_eval_v1.json");
        String tag = opt.getOrDefault("tag", "trace1");
        String qids = opt.get("qids");
        boolean all = opt.containsKey("all");

        Map<String, ObjectNode> gold = new LinkedHashMap<>();
        for (ObjectNode row : loadGold(goldPath)) {
            gold.put(text(row, "qid"), row);
        }

        List<String> wanted = new ArrayList<>();
        if (qids != null) {
            for (String qid : qids.split(",")) {
                if (!qid.isBlank()) wanted.add(qid.trim());
            }
        } else if (all || !Files.exists(Path.of(evalPath))) {
            wanted.addAll(gold.keySet());
        } else {
            JsonNode detail = JSON.readTree(Files.readString(Path.of(evalPath), StandardCharsets.UTF_8))
                    .get("details");
            for (JsonNode row : detail) {
                if (row.get("rank").isNull()) wanted.add(text(row, "qid"));
            }
        }

        String token = post(BASE + "/api/auth/login",
                JSON.createObjectNode().put("username", "admin").put("password", "123456"),
                null).get("data").get("token").asText();

        ArrayNode rows = JSON.createArrayNode();
        for (String qid : wanted) {
            ObjectNode item = gold.get(qid);
            if (item == null) continue;
            ObjectNode payload = JSON.createObjectNode()
                    .put("question", text(item, "question"))
                    .put("docId", item.get("doc_id").asInt());
            JsonNode body = post(BASE + "/api/knowledge/trace", payload, token).get("data");
            ArrayNode stages = (ArrayNode) body.get("stages");

            // 注意不能用「第一个不在的阶段」判断：关键词召回没命中很常见，向量通道已经把它
            // 带进池子了，后面几个阶段照样存在。真正的位置是「最后仍存在的阶段」的下一个阶段。
            int lastPresent = -1;
            for (int i = 0; i < stages.size(); i++) {
                if (stages.get(i).get("present").asBoolean()) lastPresent = i;
            }
            String lostAt;
            if (lastPresent < 0) lostAt = "未进入召回";
            else if (lastPresent + 1 < stages.size()) lostAt = text(stages.get(lastPresent + 1), "stage");
            else lostAt = null;

            System.out.printf("%s %s%n", qid, text(item, "question"));
            System.out.printf("   gold %s  %s%n", item.get("doc_id").asInt(), cut(text(item, "doc_name"), 52));
            for (JsonNode stage : stages) {
                if (!stage.get("present").asBoolean()) {
                    System.out.printf("  %-16s size=%-3d  ✗ 不在本阶段%n", text(stage, "stage"), stage.get("size").asInt());
                } else {
                    System.out.printf("  %-16s size=%-3d  第 %-2d 名（本阶段占 %d 条）%n",
                            text(stage, "stage"), stage.get("size").asInt(),
                            stage.get("rank").asInt(), stage.get("blocks").asInt());
                }
            }
            for (JsonNode note : body.path("notes")) {
                System.out.println("   · " + note.asText());
            }
            if ("未进入召回".equals(lostAt)) System.out.println("   → 向量与关键词都没召回，属于检索能力问题");
            else if (lostAt != null) System.out.println("   → 精确文档消失于：" + lostAt);
            else System.out.println("   → 全程存在");

            // 最终判定与评测同一口径：同标题的副本或更新版本也算命中。
            // 只看 docId 会把「返回了同一份通知的另一个副本」误判成丢失——
            // 库里 44% 的文档有重名副本，实践中精确 id 消失不等于用户没拿到答案。
            String goldKey = org.example.demo.util.TemporalRanker.titleKey(text(item, "doc_name"));
            int exactRank = -1;
            int familyRank = -1;
            for (int i = 0; i < body.get("final").size(); i++) {
                JsonNode row = body.get("final").get(i);
                if (exactRank < 0 && row.get("documentId").asInt() == item.get("doc_id").asInt()) {
                    exactRank = row.get("rank").asInt();
                }
                if (familyRank < 0 && sameFamily(goldKey,
                        org.example.demo.util.TemporalRanker.titleKey(text(row, "documentName")))) {
                    familyRank = row.get("rank").asInt();
                }
            }
            String verdict = exactRank > 0 ? "命中（同一文档）第 " + exactRank + " 名"
                    : familyRank > 0 ? "命中（同标题副本）第 " + familyRank + " 名" : "未命中";
            System.out.println("   → 最终：" + verdict);
            StringBuilder names = new StringBuilder("   final: ");
            for (JsonNode row : body.get("final")) {
                names.append(cut(text(row, "documentName"), 26)).append("(")
                        .append(row.get("documentId").asInt()).append(") | ");
            }
            System.out.println(names.substring(0, names.length() - 3));
            System.out.println();

            ObjectNode record = JSON.createObjectNode();
            record.put("qid", qid).put("question", text(item, "question"))
                    .put("doc_id", item.get("doc_id").asInt()).put("doc_name", text(item, "doc_name"))
                    .put("lost_at", lostAt).put("verdict", verdict)
                    .put("hit", exactRank > 0 || familyRank > 0)
                    .put("cost_ms", body.path("costMs").asInt());
            record.set("notes", body.path("notes"));
            record.set("stages", stages);
            record.set("final", body.get("final"));
            rows.add(record);
        }

        if (!rows.isEmpty()) {
            System.out.println("=".repeat(60));
            long hit = 0;
            for (JsonNode row : rows) if (row.get("hit").asBoolean()) hit++;
            System.out.printf("最终命中 %d/%d（含同标题副本）%n", hit, rows.size());

            // 只对「最终没拿到答案」的那部分统计丢失阶段，否则会被正确替换的样本稀释
            Map<String, Integer> counter = new LinkedHashMap<>();
            int missCount = 0;
            long costSum = 0;
            for (JsonNode row : rows) {
                costSum += row.get("cost_ms").asInt();
                if (!row.get("hit").asBoolean()) {
                    missCount++;
                    String key = text(row, "lost_at") != null ? text(row, "lost_at") : "进了最终结果但被判不相关";
                    counter.merge(key, 1, Integer::sum);
                }
            }
            if (missCount > 0) {
                System.out.printf("%n未命中样本的丢失阶段（%d 条）：%n", missCount);
                counter.entrySet().stream()
                        .sorted((a, b) -> b.getValue() - a.getValue())
                        .forEach(e -> System.out.printf("  %-24s %d 条%n", e.getKey(), e.getValue()));
            }
            System.out.printf("%n平均耗时 %d ms%n", costSum / rows.size());
        }

        Path out = Path.of("tools/_trace_" + tag + ".json");
        writeJson(out, rows);
        System.out.println("\n结果已写入 " + out);
    }

    private static String cut(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, max);
    }

    private TraceGold() {
    }
}
