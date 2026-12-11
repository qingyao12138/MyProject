package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.service.ModelGateway;
import org.example.demo.service.DocumentSummaryService;
import org.example.demo.util.DocumentTitle;
import org.example.demo.util.PgVectors;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

/**
 * 文档摘要索引构建。
 * <p>
 * 两级摘要的设计取舍：
 * <ul>
 *   <li><b>抽取式</b>把文件名、章节标题、首段正文按固定格式拼在一起。它读起来不像"摘要"，
 *       但对向量检索来说恰好是密度最高的信号——检索问句里出现的往往是"哪份文件""关于什么"
 *       这类整体信息，而这些信息本来就在标题和章节名里。零调用成本，2 万篇一分钟铺满，
 *       保证文档级召回没有覆盖空洞。</li>
 *   <li><b>模型摘要</b>会补上抽取式做不到的一件事：把散落在正文里的条件、对象、标准
 *       归纳成"这份文件规定了什么"。它更接近学生提问时的表述，但对全量文档调用模型
 *       既慢又有费用，所以按批精化，先把重点文档（块数多的、通知类正文长的）升级。</li>
 * </ul>
 * 两条路写同一张表、同一列，检索侧不区分来源；{@code origin} 只用来决定"还要不要精化"。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentSummaryServiceImpl implements DocumentSummaryService {

    /**
     * 抽取式摘要里正文节选的字数。
     * <p>
     * 600 字大约是一个块的长度，足够覆盖导语与第一条要求；再多边际收益很低，
     * 反而把章节标题的权重稀释掉。
     */
    private static final int HEAD_CHARS = 600;

    /**
     * 最多列几个章节。长文档动辄二十几章，列全了摘要就变成目录
     */
    private static final int CHAPTER_LIMIT = 6;

    /**
     * 单个章节名截断长度，防止一个长标题吃掉半条摘要
     */
    private static final int CHAPTER_LABEL_LIMIT = 20;

    /**
     * 送给模型做摘要的正文上限。云端模型按 token 计费，
     * 1500 字已经能覆盖导语 + 正文主体，再长只是多花钱
     */
    private static final int SAMPLE_CHARS = 1500;

    /**
     * 模型摘要的字数上限，超出直接截断（提示词里已经约束在 200 字左右）
     */
    private static final int LLM_SUMMARY_LIMIT = 400;

    /**
     * 抽取式摘要每次编码多少篇。
     * <p>
     * 32 是实测的折中：单条编码 250ms（几乎全是往返与调度开销），32 条一次约 1.6s，
     * 折合 50ms/篇；再往上加，显存占用和单次响应时间都开始影响其他请求（检索也在用同一个模型）。
     */
    private static final int EMBED_BATCH = 32;

    private static final Pattern CHAPTER_PREFIX = Pattern.compile("^【[^】]*】\\s*");

    /**
     * 模型输出里「关键词：」这一行，前面允许有列表符号
     */
    private static final Pattern KEYWORD_LINE = Pattern.compile("(?m)^\\s*关键词\\s*[:：].*$");

    private final JdbcTemplate jdbcTemplate;

    private final EmbeddingModel embeddingModel;

    private final ModelGateway modelGateway;

    @Override
    public Map<String, Object> buildExtractive(int limit) {
        int size = Math.max(1, Math.min(limit, 5000));
        List<DocHead> pending = pending(size, false);
        long start = System.currentTimeMillis();
        int done = 0;
        int failed = 0;
        // 一批一次编码：bge-m3 单条编码的耗时几乎全在往返与调度上（实测单条 250ms，
        // 32 条一起 1.6s，即 50ms/条），2 万篇按单条跑要 90 分钟，按批跑 15 分钟
        for (int from = 0; from < pending.size(); from += EMBED_BATCH) {
            List<DocHead> window = pending.subList(from, Math.min(from + EMBED_BATCH, pending.size()));
            List<Draft> drafts = new ArrayList<>(window.size());
            for (DocHead doc : window) {
                try {
                    drafts.add(draft(doc));
                } catch (Exception e) {
                    failed++;
                    log.warn("抽取式摘要失败，文档 {}：{}", doc.id(), e.getMessage());
                }
            }
            if (drafts.isEmpty()) {
                continue;
            }
            try {
                List<float[]> vectors = embeddingModel.embed(drafts.stream().map(Draft::embedText).toList());
                saveAll(drafts, vectors, "extractive");
                done += drafts.size();
            } catch (Exception e) {
                failed += drafts.size();
                log.warn("摘要向量编码失败（本批 {} 篇跳过）：{}", drafts.size(), e.getMessage());
            }
            if (done > 0 && done % 640 == 0) {
                log.info("抽取式摘要进度 {}/{}", done, pending.size());
            }
        }
        long cost = System.currentTimeMillis() - start;
        log.info("抽取式摘要完成：成功 {} 篇，失败 {} 篇，耗时 {}ms", done, failed, cost);
        return statsOf("extractive", pending.size(), done, failed, cost);
    }

    @Override
    public Map<String, Object> buildLlm(int limit, int concurrency) {
        int size = Math.max(1, Math.min(limit, 5000));
        int workers = Math.max(1, Math.min(concurrency, 16));
        List<DocHead> pending = pending(size, true);
        long start = System.currentTimeMillis();
        int done = 0;
        int failed = 0;
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            // 按窗口提交，而不是一次性把几千个任务丢进去：模型接口的并发上限很低，
            // 排队过长只会让超时先在客户端堆积，看不出是服务端慢还是自己挤
            for (int from = 0; from < pending.size(); from += workers) {
                List<DocHead> window = pending.subList(from, Math.min(from + workers, pending.size()));
                List<Future<Boolean>> futures = new ArrayList<>(window.size());
                for (DocHead doc : window) {
                    futures.add(pool.submit(() -> summarizeWithModel(doc)));
                }
                for (Future<Boolean> future : futures) {
                    try {
                        if (Boolean.TRUE.equals(future.get())) {
                            done++;
                        } else {
                            failed++;
                        }
                    } catch (InterruptedException e) {
                        // 线程被中断（应用停机、请求超时）时不要吞掉中断标志，
                        // 否则外层循环会带着"已被中断"的状态继续跑完几千篇
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("摘要构建被中断", e);
                    } catch (ExecutionException e) {
                        failed++;
                        log.warn("模型摘要失败：{}", e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
                    }
                }
                if (done > 0 && done % 50 == 0) {
                    log.info("模型摘要进度 {}/{}", done, pending.size());
                }
            }
        } finally {
            pool.shutdown();
        }
        long cost = System.currentTimeMillis() - start;
        log.info("模型摘要完成：成功 {} 篇，失败 {} 篇，耗时 {}ms", done, failed, cost);
        return statsOf("llm", pending.size(), done, failed, cost);
    }

    @Override
    public void summarizeOne(Long documentId) {
        DocHead doc = one(documentId);
        if (doc == null) {
            return;
        }
        Draft draft = draft(doc);
        saveAll(List.of(draft), List.of(embeddingModel.embed(draft.embedText())), "extractive");
    }

    @Override
    public Map<String, Object> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("documents", count("""
                SELECT count(*) FROM documents WHERE status = 1 AND deleted = 0
                """));
        result.put("summarized", count("""
                SELECT count(*) FROM document_summaries s
                JOIN documents d ON d.id = s.document_id AND d.status = 1 AND d.deleted = 0
                """));
        result.put("extractive", count("""
                SELECT count(*) FROM document_summaries s
                JOIN documents d ON d.id = s.document_id AND d.status = 1 AND d.deleted = 0
                WHERE s.origin = 'extractive'
                """));
        result.put("llm", count("""
                SELECT count(*) FROM document_summaries s
                JOIN documents d ON d.id = s.document_id AND d.status = 1 AND d.deleted = 0
                WHERE s.origin = 'llm'
                """));
        result.put("missing", count("""
                SELECT count(*) FROM documents d
                WHERE d.status = 1 AND d.deleted = 0
                  AND EXISTS (SELECT 1 FROM document_chunks dc WHERE dc.document_id = d.id)
                  AND NOT EXISTS (SELECT 1 FROM document_summaries s WHERE s.document_id = d.id)
                """));
        return result;
    }

    // ------------------------------------------------------------------
    // 构建
    // ------------------------------------------------------------------

    /**
     * 抽取式摘要：标题 + 来源 + 章节 + 首段。
     * <p>
     * 不调模型，只用已经在库里的结构信息。之所以还值得算一次 embedding：
     * 这条文本里同时含有"谁发的""讲什么""分几章"，正是文档级召回需要的全部线索。
     */
    private Draft draft(DocHead doc) {
        String title = DocumentTitle.of(doc.filename());
        List<String> chapters = chapters(doc.id());
        String head = head(doc.id());

        StringBuilder builder = new StringBuilder();
        builder.append("《").append(title.isEmpty() ? doc.filename() : title).append("》");
        if (doc.source() != null && !doc.source().isBlank()) {
            builder.append("｜来源：").append(doc.source().trim());
        }
        if (doc.year() != null) {
            builder.append("｜").append(doc.year()).append(" 年");
        }
        if (!chapters.isEmpty()) {
            builder.append("｜章节：").append(String.join("、", chapters));
        }
        builder.append("｜正文：").append(head);

        String summary = builder.toString();
        String embedText = title.isEmpty() ? summary : title + "\n" + summary;
        return new Draft(doc.id(), summary, String.join(" ", chapters), embedText);
    }

    /**
     * 模型摘要：让模型读节选后写一段"这份资料规定了什么"。
     * <p>
     * 提示词刻意要求「先说清管什么事」而不是「概括主要内容」：检索时学生问的正是前者，
     * 写成"本文介绍了……"的摘要与问句在向量空间里离得很远。
     */
    private boolean summarizeWithModel(DocHead doc) {
        // 只认云端模型的质量。云端不可用时网关会切到本地 7B，而 7B 写的摘要
        // 与云端不是一回事（更口语、更容易漏掉"对谁生效"），混进 origin='llm' 里
        // 等于悄悄降低了这一层的质量且事后无法区分。所以批处理期间宁可跳过。
        if (modelGateway.degraded()) {
            return false;
        }
        String title = DocumentTitle.of(doc.filename());
        String sample = head(doc.id(), SAMPLE_CHARS);
        if (sample.isBlank()) {
            return false;
        }
        String prompt = """
                你是高校知识库的文档摘要器。下面是一份资料的文件名与正文节选，
                请写一段摘要，供检索系统判断「这份资料是不是在讲学生问的那件事」。

                文件名：%s
                正文节选：%s

                要求：
                1. 第一句必须说清这份资料管什么事、对谁生效（例如「本文件规定了高职学生转专业的
                   申请条件、办理流程与学籍处理办法」），不要写「本文」「该文档」这类空话。
                2. 再用一到两句补充它实际包含的关键信息：时间、对象、条件、标准、地点，只写节选里有的，
                   不要推测、不要评价重要性。
                3. 总长 120~200 字，一段连续的文字，不要分点、不要小标题、不要换行。
                4. 最后另起一行，输出「关键词：」加 4~8 个节选中出现过的名词，用空格分隔。

                只输出摘要和关键词行，不要任何解释。
                """.formatted(title.isEmpty() ? doc.filename() : title, sample);

        String text;
        try {
            text = modelGateway.callFast(new Prompt(prompt), "文档摘要");
        } catch (Exception e) {
            log.warn("模型摘要调用失败，文档 {}：{}", doc.id(), e.getMessage());
            return false;
        }
        if (text == null || text.isBlank()) {
            return false;
        }

        String keywords = "";
        var matcher = KEYWORD_LINE.matcher(text);
        if (matcher.find()) {
            keywords = matcher.group().replaceFirst("^\\s*关键词\\s*[:：]", "").trim();
            text = matcher.replaceAll("").trim();
        }
        String summary = text.replaceAll("\\s*\\n\\s*", "").trim();
        if (summary.length() < 20) {
            log.warn("模型摘要过短，放弃，文档 {}：{}", doc.id(), summary);
            return false;
        }
        if (summary.length() > LLM_SUMMARY_LIMIT) {
            summary = summary.substring(0, LLM_SUMMARY_LIMIT);
        }
        save(doc.id(), summary, keywords, "llm", title);
        return true;
    }

    /**
     * 写库并同步算向量。
     * <p>
     * 向量输入用「标题 + 摘要」而不是只有摘要：标题里的单位名（马克思主义学院、教务处）
     * 是文档级召回最有效的判别特征，而摘要里常常只写"本文件"。
     */
    private void save(Long documentId, String summary, String keywords, String origin, String title) {
        String embedText = title.isEmpty() ? summary : title + "\n" + summary;
        saveAll(List.of(new Draft(documentId, summary, keywords, embedText)),
                List.of(embeddingModel.embed(embedText)), origin);
    }

    /**
     * 批量写库。抽取式摘要按 32 篇一批编码，写库也按批提交，避免 2 万次单条 INSERT
     */
    private void saveAll(List<Draft> drafts, List<float[]> vectors, String origin) {
        List<Object[]> args = new ArrayList<>(drafts.size());
        for (int i = 0; i < drafts.size(); i++) {
            Draft draft = drafts.get(i);
            args.add(new Object[]{draft.documentId(), draft.summary(), draft.keywords(),
                    PgVectors.toLiteral(vectors.get(i)), origin, draft.summary().length()});
        }
        jdbcTemplate.batchUpdate("""
                INSERT INTO document_summaries(document_id, summary, keywords, embedding, origin, char_count, updated_at)
                VALUES (?, ?, ?, ?::vector, ?, ?, NOW())
                ON CONFLICT (document_id) DO UPDATE
                   SET summary = EXCLUDED.summary,
                       keywords = EXCLUDED.keywords,
                       embedding = EXCLUDED.embedding,
                       origin = EXCLUDED.origin,
                       char_count = EXCLUDED.char_count,
                       updated_at = NOW()
                """, args);
    }

    // ------------------------------------------------------------------
    // 取数
    // ------------------------------------------------------------------

    /**
     * 待处理文档：已审核、未删除、有分块、还没有（或还不是模型版）摘要。
     * <p>
     * 按分块数降序取：块数多的通常是正文长的制度文件、通知，正是摘要索引收益最大的一批；
     * 反过来先做只有一块的短页面，跑完一半覆盖率也救不回任何一个难问题。
     */
    private List<DocHead> pending(int limit, boolean llmOnly) {
        String condition = llmOnly
                ? "AND NOT EXISTS (SELECT 1 FROM document_summaries s WHERE s.document_id = d.id AND s.origin = 'llm')"
                : "AND NOT EXISTS (SELECT 1 FROM document_summaries s WHERE s.document_id = d.id)";
        return jdbcTemplate.query("""
                SELECT d.id AS id,
                       d.filename AS filename,
                       d.source AS source,
                       EXTRACT(YEAR FROM d.published_at)::int AS yr,
                       count(dc.id) AS chunks
                FROM documents d
                JOIN document_chunks dc ON dc.document_id = d.id
                WHERE d.status = 1 AND d.deleted = 0
                """ + condition + """
                GROUP BY d.id, d.filename, d.source, d.published_at
                ORDER BY count(dc.id) DESC, d.id
                LIMIT ?
                """, (rs, rowNum) -> new DocHead(
                rs.getLong("id"),
                rs.getString("filename"),
                rs.getString("source"),
                (Integer) rs.getObject("yr"),
                rs.getInt("chunks")), limit);
    }

    private DocHead one(Long documentId) {
        List<DocHead> list = jdbcTemplate.query("""
                SELECT d.id AS id,
                       d.filename AS filename,
                       d.source AS source,
                       EXTRACT(YEAR FROM d.published_at)::int AS yr,
                       (SELECT count(*) FROM document_chunks dc WHERE dc.document_id = d.id) AS chunks
                FROM documents d
                WHERE d.id = ? AND d.status = 1 AND d.deleted = 0
                """, (rs, rowNum) -> new DocHead(
                rs.getLong("id"),
                rs.getString("filename"),
                rs.getString("source"),
                (Integer) rs.getObject("yr"),
                rs.getInt("chunks")), documentId);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 章节名。分块时 {@code 【文档·章节】} 会写进块首，这里把方括号里的内容按出现顺序去重取出。
     * <p>
     * 两个细节都踩过：
     * <ul>
     *   <li>必须按首块 id 排序。{@code SELECT DISTINCT ... LIMIT 8} 返回的是字母序
     *       （第一章、第七章、第九章、第二章……），摘要读起来像目录乱码；</li>
     *   <li>前缀里的文档名要剥掉。原文是「中共中央 国务院印发…条例_4481 · 第一章 总则」，
     *       8 个章节各重复一遍上百字的文件名，摘要会被文件名占满，正文一个字都挤不进去。</li>
     * </ul>
     */
    private List<String> chapters(Long documentId) {
        return jdbcTemplate.queryForList("""
                SELECT chapter FROM (
                    SELECT substring(content from '^【([^】]{1,60})】') AS chapter, min(id) AS first_id
                    FROM document_chunks
                    WHERE document_id = ? AND content LIKE '【%'
                    GROUP BY 1
                ) t
                ORDER BY first_id
                LIMIT ?
                """, String.class, documentId, CHAPTER_LIMIT)
                .stream()
                .map(DocumentSummaryServiceImpl::chapterLabel)
                .filter(label -> !label.isEmpty())
                .toList();
    }

    /**
     * 从「文档名 · 章节名」里取章节名；没有分隔符就整串返回。
     * 过长时截断，避免一个章节名吃掉半条摘要
     */
    private static String chapterLabel(String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw;
        int divider = text.lastIndexOf(" · ");
        if (divider > 0 && divider + 3 < text.length()) {
            text = text.substring(divider + 3);
        }
        text = text.replace('_', ' ').trim();
        return text.length() > CHAPTER_LABEL_LIMIT ? text.substring(0, CHAPTER_LABEL_LIMIT) : text;
    }

    private String head(Long documentId) {
        return head(documentId, HEAD_CHARS);
    }

    /**
     * 正文开头若干字：取前三个块拼起来再截断。
     * <p>
     * 不按块数取全篇：摘要输入只需要"开头讲了什么"，而把整篇读完既慢又会把后半段的
     * 附则、附件清单混进摘要，让摘要偏向细枝末节。
     */
    private String head(Long documentId, int limit) {
        List<String> contents = jdbcTemplate.queryForList("""
                SELECT content FROM document_chunks WHERE document_id = ? ORDER BY id LIMIT 3
                """, String.class, documentId);
        StringBuilder builder = new StringBuilder();
        for (String content : contents) {
            if (content == null) {
                continue;
            }
            builder.append(CHAPTER_PREFIX.matcher(content).replaceFirst(""));
            if (builder.length() >= limit) {
                break;
            }
        }
        String text = builder.toString().replaceAll("\\s+", " ").trim();
        return text.length() > limit ? text.substring(0, limit) : text;
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private Map<String, Object> statsOf(String origin, int pending, int done, int failed, long cost) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("origin", origin);
        result.put("pendingAtStart", pending);
        result.put("built", done);
        result.put("failed", failed);
        result.put("costMs", cost);
        result.putAll(stats());
        return result;
    }

    /**
     * 摘要构建用的最小文档信息。块用于排序，年份与来源会写进抽取式摘要正文
     */
    private record DocHead(Long id, String filename, String source, Integer year, int chunks) {
    }

    /**
     * 待写入的一条摘要：正文、关键词、以及真正送去编码的文本。
     * <p>
     * 编码文本与展示文本分开：编码用「标题 + 正文」，展示只存正文——
     * 标题已经单独参与检索加权，重复存进 summary 会让前端看到两个标题。
     */
    private record Draft(Long documentId, String summary, String keywords, String embedText) {
    }
}
