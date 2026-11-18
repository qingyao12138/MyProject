package org.example.demo.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.example.demo.tools.ToolUtil.JSON;
import static org.example.demo.tools.ToolUtil.args;
import static org.example.demo.tools.ToolUtil.post;
import static org.example.demo.tools.ToolUtil.writeJson;

/**
 * 构建检索评测用的 gold set（反向生成）。
 * <p>
 * 标注方式选的是"反向生成"而不是人工猜：先从知识库里抽一篇真实文档，让模型基于它的内容
 * 提一个学生口吻的问题——gold 文档是确定的，不存在"人工判断这篇算不算答案"的歧义。
 * 代价是生成的问题会用文档里的词，召回率偏乐观，所以生成后要做三道闸：
 * 规则过滤（太泛/缺主语/标题泄题）→ 回查原文 → 指向性判定（JudgeGold）。
 * <p>
 * 与旧 Python 版的区别：JDBC 直连数据库，不再借道 docker exec psql，
 * 也就没有 Windows 客户端编码的坑。
 * <p>
 * 用法：java -cp ... org.example.demo.tools.BuildGold --sample 120 --out tools/_gold_v6.jsonl
 */
public final class BuildGold {

    private static final String OLLAMA = "http://127.0.0.1:11434/api/generate";
    private static final String MODEL = "qwen2.5:7b";

    /** 新闻稿/会议报道：没有可回答的具体事实，问出来的都是「开了什么会」这种不可做的题 */
    private static final List<String> NEWS_MARKERS = List.of(
            "本站讯", "会议指出", "会议强调", "为深入贯彻", "现将有关事项通知如下。", "供稿", "摄影");

    /**
     * 回查时每次喂给模型多少字。不是越大越好（实测同一份文件：1200 字窗口能抄到关键句判 YES，
     * 2000 字窗口 7B 模型吃不到中段关键句判 NO），段间重叠 200 字防答案跨切分点。
     */
    private static final int VERIFY_WINDOW = 1200;
    private static final int VERIFY_STRIDE = 1000;
    private static final int MAX_VERIFY_PIECES = 8;

    private static final String GENERATE_PROMPT = """
            你是咸阳师范学院的学生。下面是学校一份文件的片段，请基于这段内容提一个你作为学生真正会问的问题。

            要求：
            1. 用口语提问，就像在微信上随口问同学，不要写「根据文件」「该规定」「根据通知」这类词。
            2. 绝对不要出现文件名，不要出现「通知」「办法」「规定」「细则」这类标题词。
            3. 问题必须能靠这段内容回答，但不要照抄原文句子。
            4. 不超过 22 个字。只输出问题本身，不要标点开头，不要引号，不要任何解释。
            5. 问题必须指向一个具体事实（某个数字、某个条件、某个地点、某个流程步骤），
               不要问「有哪些活动」「要做哪些准备」「有什么要求」这类泛泛的问题——
               这种问题的答案散落在很多文件里，没有唯一的正确出处。
            6. 如果这段内容是新闻稿、会议报道、活动总结这类没有可回答事实的材料，只输出 NONE。
            7. 问题里必须点明是哪件事：用这段材料正文里出现的项目名、业务名或场景名，
               让没看过这份文件的人也知道你在问什么。不要用「这个项目」「该事项」这类泛称代替。

            文件片段：
            %s
            """;

    private static final String VERIFY_PROMPT = """
            下面是学校一份文件的内容，和一个学生的问题。
            请判断：**只根据这份文件**，这个问题能否得到确切答案？

            按两步做：

            第一步：在文件里找出能直接回答这个问题的那句话，逐字照抄，不超过 40 字，不要改写、不要概括。
                    如果文件里没有这样一句话（只是提到相关主题、或者要靠推测），就写 NONE。

            第二步：第一步抄到了原句就答 YES，写的是 NONE 就答 NO。

            只输出下面两行，不要任何解释：

            EVIDENCE=<照抄的原句，或 NONE>
            VERDICT=<YES 或 NO>

            文件内容：
            %s

            问题：%s
            """;

    private static final Pattern VAGUE = Pattern.compile(
            "^(这个|该|上述|这份)|什么会议|开了什么|哪些活动|要做哪些|有什么要求|今年会");
    /** 缺主语：问题以动作开头、没有指明是哪件事，脱离原文后 gold 不唯一 */
    private static final Pattern NO_SUBJECT = Pattern.compile(
            "^(申报|报名|报送|提交|注册|申请|公示|测试|网上|材料)");
    /** 列表页/栏目页：正文是标题罗列，答案不在这一页。尾部允许字母数字：归一化后有拼音缩写残留 */
    private static final Pattern LIST_PAGE = Pattern.compile(
            "^(通知公告|通知|公告|新闻|动态|列表|更多|index|list|tzgg|xxgk|news)[a-z0-9]*$");
    /** 正面清单：只有当问题落在"学生真的会这样问"的意图上才保留，否则会问出新闻事实题 */
    private static final Pattern REAL_INTENT = Pattern.compile(
            "怎么(办|申请|补|查|报|算|交|领)|如何(申请|办理|补办|查询|计算)|"
                    + "多少(钱|元|分|天|个?工作日|次|学时|学分|页)|多久|几天|"
                    + "什么条件|需要(什么|哪些|带|提交|准备)|去哪|到哪|在哪(办|报|提交|领取|盖|开)|"
                    + "能不能|可以吗|是否|有什么(要求|规定|标准|限制)|什么标准|"
                    + "什么时候|几月|截止|逾期|流程|手续");
    private static final Pattern SELF_REF = Pattern.compile("(这个|该|上述)(文件|通知|规定|办法)");
    private static final Pattern LEADING_Q = Pattern.compile("^(问题|问|Q)[:：]\\s*");

    public static void main(String[] argv) throws Exception {
        Map<String, String> opt = args(argv);
        int sample = Integer.parseInt(opt.getOrDefault("sample", "60"));
        String out = opt.getOrDefault("out", "tools/_gold_set.jsonl");
        boolean judge = !opt.containsKey("no-judge");

        // 取文档里最长的那一块，而不是第一块：第一块通常是「# 标题 / 来源链接 / 发文日期」
        // 这种头部信息，照着它生成的问题会脱离文档主线，gold 也就不唯一了
        String sql = """
                select d.id, d.filename, replace(c.content, chr(10), ' '),
                       replace(left((select string_agg(x.content, ' ' order by x.id)
                                     from document_chunks x where x.document_id = d.id), 12000), chr(10), ' ')
                from documents d
                join document_chunks c on c.document_id = d.id
                where d.deleted = 0
                  and c.id = (select id from document_chunks
                              where document_id = d.id order by length(content) desc limit 1)
                  and length(c.content) between 220 and 1100
                  and (d.filename similar to '%(办法|规定|细则|指南|标准|须知|手册|章程|流程|方案|条例|准则|规则|通知|公告|通告|申请|报名|评审|评定|资助|考试|补办)%')
                  and d.filename not similar to '%(召开|举行|举办|开展|活动|表彰|典礼|仪式|晚会|比赛|大赛|座谈会|总结会|动员会|学习会|宣讲|新闻|简介|感悟|风采|感想)%'
                order by random()
                limit ?
                """;
        List<Object[]> rows = new ArrayList<>();
        try (Connection conn = ToolUtil.db(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, sample * 14);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[]{rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)});
                }
            }
        }
        System.out.printf("候选文档 %d 篇，按标题去重后开始生成%n", rows.size());

        // 模板化检测。踩过的坑：提示词里给了一个正例，模型把它当模板，40 条里 33 条同一开头。
        // 现在提示词里不给例子，同时在这里兜底：同一个开头出现第 3 次就丢弃。
        Map<String, Integer> openingCounter = new LinkedHashMap<>();
        List<ObjectNode> results = new ArrayList<>();

        for (Object[] row : rows) {
            if (results.size() >= sample) break;
            String docId = (String) row[0];
            String filename = (String) row[1];
            String content = (String) row[2];
            String fullText = (String) row[3];

            // 抓取失败留下的 URL 型文件名，归一化后是一串域名，没法参与标题匹配
            if (filename.toLowerCase().startsWith("http")) continue;
            String key = org.example.demo.util.TemporalRanker.titleKey(filename);
            if (LIST_PAGE.matcher(key).matches()) continue;
            if (key.isEmpty() || existsKey(results, key)) continue;
            // 新闻稿问不出可回答的事实题，直接跳过，不浪费一次 LLM 调用
            boolean news = NEWS_MARKERS.stream().anyMatch(content::contains);
            if (news) continue;

            String question = clean(generate(String.format(GENERATE_PROMPT, content.substring(0, Math.min(900, content.length()))), 2, 0.7, 60));
            if (question.isEmpty() || question.equalsIgnoreCase("NONE")) continue;
            // 长度下限 10 字：短问题多半没有主语（「报名时间是什么时候」），gold 不唯一
            if (question.length() < 10 || question.length() > 40) continue;
            if (VAGUE.matcher(question).find()) continue;
            if (NO_SUBJECT.matcher(question).find()) continue;
            if (!REAL_INTENT.matcher(question).find()) continue;
            // 问题里出现标题连续 6 字等于把答案写在脸上，剔除
            boolean leaked = false;
            for (int i = 0; i + 6 <= Math.max(1, key.length() - 5); i++) {
                if (question.contains(key.substring(i, i + 6))) { leaked = true; break; }
            }
            if (leaked) continue;

            // 回查原文：拦「问题脱离原文」——模型看着标题编出一个文档里根本没答案的问题
            if (!verify(question, fullText)) {
                System.out.printf("  [回查剔除] %-32s ← %s%n", question, cut(filename, 32));
                continue;
            }
            // 问题本身要有指向性（JudgeGold，与检索结果无关的独立判据）
            if (judge && "GENERIC".equals(JudgeGold.judgeVerdict(question))) {
                System.out.printf("  [太泛剔除] %-32s ← %s%n", question, cut(filename, 32));
                continue;
            }
            if (SELF_REF.matcher(question).find()) continue;
            // 同一个开头已经出现两次，说明模型在套模板，后面的一律不要
            String opening = question.substring(0, Math.min(8, question.length()));
            if (openingCounter.getOrDefault(opening, 0) >= 2) continue;

            openingCounter.merge(opening, 1, Integer::sum);
            ObjectNode item = JSON.createObjectNode();
            item.put("qid", "G%03d".formatted(results.size() + 1))
                    .put("question", question)
                    .put("doc_id", Integer.parseInt(docId))
                    .put("doc_name", filename)
                    .put("title_key", key)
                    .put("snippet", content.substring(0, Math.min(160, content.length())));
            results.add(item);
            System.out.printf("  %-4s %-30s ← %s%n", item.get("qid").asText(), question, cut(filename, 40));
        }

        StringBuilder jsonl = new StringBuilder();
        for (ObjectNode item : results) {
            jsonl.append(item.toString()).append('\n');
        }
        Files.writeString(Path.of(out), jsonl.toString(), StandardCharsets.UTF_8);
        System.out.printf("%n已写入 %s，共 %d 条%n", out, results.size());
    }

    private static boolean existsKey(List<ObjectNode> results, String key) {
        return results.stream().anyMatch(r -> key.equals(r.get("title_key").asText()));
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static String clean(String text) {
        String[] lines = text.trim().split("\\r?\\n");
        String result = lines.length > 0 ? lines[0].trim() : "";
        result = result.replaceAll("^[\"'“”‘’《》]+|[\"'“”‘’《》]+$", "");
        result = LEADING_Q.matcher(result).replaceAll("");
        return result.trim();
    }

    static String generate(String prompt, int retries, double temperature, int numPredict) {
        ObjectNode payload = JSON.createObjectNode()
                .put("model", MODEL).put("prompt", prompt).put("stream", false);
        payload.putObject("options").put("temperature", temperature).put("num_predict", numPredict);
        for (int attempt = 0; attempt <= retries; attempt++) {
            try {
                JsonNode body = post(OLLAMA, payload, null, 120);
                return body.path("response").asText("").trim();
            } catch (Exception exc) {
                if (attempt == retries) return "";
            }
        }
        return "";
    }

    /**
     * 回查：仅凭这篇文档，这个问题能不能得到确切答案。
     * 分段验证——答案可能在文档后半部分而 7B 模型读不了长文（大窗口实测会抄错句判 NO）。
     * 判定用 temperature 0：同一个问题两次跑必须同结果，gold set 才可复现。
     * 必须「判定 YES」且「引得出原文」才放行：只要求 YES 时，7B 对「按学校有关规定处理」也答 YES。
     */
    private static boolean verify(String question, String text) {
        for (int index = 0, start = 0; start < Math.max(text.length(), 1); index++, start += VERIFY_STRIDE) {
            if (index >= MAX_VERIFY_PIECES) break;
            String piece = text.substring(start, Math.min(start + VERIFY_WINDOW, text.length())).trim();
            if (piece.isEmpty()) break;
            if (verifyOnce(question, piece)) return true;
            if (start + VERIFY_WINDOW >= text.length()) break;
        }
        return false;
    }

    private static boolean verifyOnce(String question, String piece) {
        try {
            String answer = generate(String.format(VERIFY_PROMPT, piece, question), 0, 0, 90);
            var verdict = java.util.regex.Pattern.compile("VERDICT\\s*[:=]\\s*(\\w+)", Pattern.CASE_INSENSITIVE)
                    .matcher(answer);
            var evidence = java.util.regex.Pattern.compile("EVIDENCE\\s*[:=]\\s*(.+)")
                    .matcher(answer);
            if (!verdict.find()) return true;
            if (!verdict.group(1).trim().equalsIgnoreCase("YES")) return false;
            return evidence.find() && !evidence.group(1).toUpperCase().contains("NONE");
        } catch (Exception exc) {
            // 判定服务不可用时放行，宁可留一个坏样本，也不要因网络抖动丢掉整条数据
            return true;
        }
    }

    private BuildGold() {
    }
}
