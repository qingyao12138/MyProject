package org.example.demo.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.example.demo.tools.ToolUtil.JSON;
import static org.example.demo.tools.ToolUtil.args;
import static org.example.demo.tools.ToolUtil.loadGold;
import static org.example.demo.tools.ToolUtil.post;
import static org.example.demo.tools.ToolUtil.text;
import static org.example.demo.tools.ToolUtil.writeJson;

/**
 * 判断 gold set 里的问题本身是否足以定位到唯一一份文件。
 * <p>
 * 为什么要有这一步：gold 里有相当一部分问句不带任何限定——「投标截止时间是什么时候？」。
 * 学校语料里有几十份招标公告都写着投标截止时间，可金标只认其中一份；这类样本无论怎么调
 * 检索都拿不到分，混在总数里会把真实进步压平。判据必须和检索结果无关，否则就是
 * 「检索没召回，所以问题不可判」的循环论证——所以交给模型只读问题、不看检索结果做判断。
 * <p>
 * 输出 tools/_gold_judge_&lt;gold&gt;.json：{qid: "SPECIFIC" | "GENERIC", ...}
 */
public final class JudgeGold {

    private static final String OLLAMA = "http://127.0.0.1:11434/api/chat";
    private static final String MODEL = "qwen2.5:7b";

    private static final String PROMPT = """
            你是学校的行政办公室老师，每天要回答学生的问题。

            下面是学生的一句话问题。请只根据这句话判断：不看任何上下文，你知不知道他问的是**哪一件具体的事**？

            判断标准：
            - 如果这句话里带了限定（某个项目名、某个部门、某个年份、某个具体场景），能对应到学校里的**一份**文件，
              回答 SPECIFIC。
            - 如果这句话可以对应到学校里**很多份**不同的文件（比如「投标截止时间是什么时候」——每年几十个招标项目都有
              自己的截止时间；「申请材料有哪些」——几十个通知都列了材料），回答 GENERIC。
            - 补充一条硬规则：如果整句话里没有任何具体限定（项目名、部门、年份、文号、专有名称），只剩下通用业务词
              （报名、流程、材料、时间、条件、要求），默认按 GENERIC 处理——学校每学期都会发一批同类通知。

            只输出一个英文单词：SPECIFIC 或 GENERIC。不要解释。

            学生的问题：%s""";

    private static String ask(String question, int retries) {
        ObjectNode payload = JSON.createObjectNode()
                .put("model", MODEL)
                .put("stream", false);
        payload.putArray("messages").addObject().put("role", "user")
                .put("content", String.format(PROMPT, question));
        ObjectNode options = payload.putObject("options");
        options.put("temperature", 0).put("num_predict", 8);
        for (int attempt = 0; attempt <= retries; attempt++) {
            try {
                JsonNode body = post(OLLAMA, payload, null, 120);
                return body.get("message").get("content").asText();
            } catch (Exception exc) {
                if (attempt == retries) {
                    System.err.println("  调用失败 " + exc.getMessage());
                    return "";
                }
            }
        }
        return "";
    }

    static String parse(String text) {
        String upper = (text == null ? "" : text).toUpperCase();
        if (upper.contains("GENERIC")) return "GENERIC";
        if (upper.contains("SPECIFIC")) return "SPECIFIC";
        return "UNKNOWN";
    }

    /** 供 BuildGold 生成期门槛复用：判一个问题是否自带指向性 */
    static String judgeVerdict(String question) {
        return parse(ask(question, 2));
    }

    public static void main(String[] argv) throws Exception {
        Map<String, String> opt = args(argv);
        String goldPath = opt.getOrDefault("gold", "tools/_gold_v4.jsonl");

        var rows = loadGold(goldPath);
        Map<String, String> verdicts = new LinkedHashMap<>();
        for (ObjectNode row : rows) {
            String verdict = parse(ask(text(row, "question"), 2));
            verdicts.put(text(row, "qid"), verdict);
            System.out.printf("%-5s %-9s %s%n", text(row, "qid"), verdict, text(row, "question"));
        }

        long generic = verdicts.values().stream().filter("GENERIC"::equals).count();
        long unknown = verdicts.values().stream().filter("UNKNOWN"::equals).count();
        System.out.printf("%nSPECIFIC %d / GENERIC %d / 未判出 %d（共 %d）%n",
                rows.size() - generic - unknown, generic, unknown, rows.size());

        String name = Path.of(goldPath).getFileName().toString()
                .replace(".jsonl", "").replaceAll("^_", "");
        Path out = Path.of("tools/_gold_judge_" + name + ".json");
        ObjectNode verdictJson = JSON.createObjectNode();
        verdicts.forEach(verdictJson::put);
        writeJson(out, verdictJson);
        System.out.println("→ " + out);
    }
}
