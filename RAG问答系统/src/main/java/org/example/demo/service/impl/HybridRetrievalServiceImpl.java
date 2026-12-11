package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.client.RerankClient;
import org.example.demo.entity.Document;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.config.RagProperties;
import org.example.demo.mapper.ChunkSearchMapper;
import org.example.demo.service.RetrievalService;
import org.example.demo.util.ChineseTokenizer;
import org.example.demo.util.DocumentTitle;
import org.example.demo.util.PgVectors;
import org.example.demo.util.QueryCache;
import org.example.demo.util.RetrievalTrace;
import org.example.demo.util.TemporalRanker;
import org.example.demo.util.TermExpansion;
import org.example.demo.vo.ChunkHit;
import org.example.demo.vo.RetrievedChunk;
import org.example.demo.vo.RetrievalFilter;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 混合检索实现。
 * <p>
 * 三阶段：
 * <ol>
 *   <li>召回：pgvector 余弦相似度取前 N，tsvector 倒排（未回填时回退 position）取前 M，两路互补；</li>
 *   <li>融合：RRF（Reciprocal Rank Fusion）按名次而非分值合并，避免两路分数量纲不同；</li>
 *   <li>重排：用向量相似度、查询词覆盖率、相邻词共现三个特征加权，挑出最终 topK。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HybridRetrievalServiceImpl implements RetrievalService {

    /**
     * 词频饱和系数，出现 1 次得 0.67，2 次 0.8，避免个别词重复堆叠刷分
     */
    private static final double TF_SATURATION = 0.5;

    /** 并行召回的等待上限：正常 embedding 是百毫秒级，30 秒已是很坏情况的余量 */
    private static final int RECALL_TIMEOUT_SECONDS = 30;

    /**
     * 判断相邻词共现时允许的字数间隔
     */
    private static final int PHRASE_GAP = 2;

    /**
     * 长词的权重加成，长词通常信息量更大
     */
    private static final double LONG_TERM_BONUS = 1.2;

    /**
     * 名录类问句：问的是「这个单位有哪些 X」「这个单位的领导是谁」或「某份资料讲什么」，
     * 答案的边界由标题划定——《设计学院_党政领导》这一份就是全部答案。
     * <p>
     * 正则刻意收得很窄，只认两种说法：一是「哪些/哪几个 + 实体名词」，
     * 二是栏目名本身（简介、机构设置、现任领导……）。通用的「需要哪些材料 / 哪些人签字」
     * 不算——它们的答案在正文的清单里，标题前缀只会干扰交叉编码器。
     * <p>
     * 第二组用字面词而不是「领导/电话/地址」这类单字，是因为后者会误伤事实型问句：
     * 「党支部书记一般需要具备多久的党龄」含「书记」，「响应文件递交的截止时间是几点」含「几点」，
     * 它们要的是正文里的一句话，不是一份《现任领导》页面。
     */
    private static final Pattern CATALOG_QUERY = Pattern.compile(
            "(哪些|哪几个|哪几种|有哪)[^，。？！]{0,6}(专业|学院|方向|课程|机构|部门|系部|教研室|实验室|书院|社团)"
                    + "|简介|概况|组织机构|机构设置|专业设置|专业介绍|学院介绍|名录|院系设置"
                    + "|党政领导|现任领导|领导班子|领导简介|历任领导|联系方式|办公电话|办公地点");

    private final ChunkSearchMapper chunkSearchMapper;
    private final EmbeddingModel embeddingModel;
    private final ChineseTokenizer tokenizer;
    private final RagProperties properties;
    private final RerankClient rerankClient;
    private final QueryCache queryCache;

    /**
     * 召回阶段专用线程池。
     * <p>
     * 向量召回（HTTP 到 ollama）、关键词召回（PostgreSQL）、IDF 统计（两次全表计数）
     * 三者互不依赖，之前是一条一条串着跑，加起来 900ms 里有一半是在等。
     * 用虚拟线程是因为这三件事都是「发请求然后阻塞等结果」，不需要 CPU 密集调度；
     * 平台线程池反而会因为池大小把并发卡住。
     */
    private static final ExecutorService RECALL_POOL = Executors.newVirtualThreadPerTaskExecutor();
    private final DocumentMapper documentMapper;

    @Override
    public RetrievalResult retrieve(String query) {
        return retrieve(query, null);
    }

    @Override
    public RetrievalResult retrieve(String query, String mode) {
        return retrieve(List.of(query), mode, null);
    }

    @Override
    public RetrievalResult retrieve(List<String> queries, String mode) {
        return retrieve(queries, mode, null);
    }

    @Override
    public RetrievalResult retrieve(List<String> queries, String mode, RetrievalFilter filter) {
        return retrieve(queries, mode, filter, null);
    }

    @Override
    public RetrievalResult retrieve(List<String> queries, String mode, RetrievalFilter filter,
                                    String extraVectorQuery) {
        // 过滤条件在入口处解析成 SQL 字面量，null 一路传到底表示该条件不参与拼接。
        // 解析只做一次，三路召回共用
        String dateFrom = filter == null ? null : filter.sqlFrom();
        String dateTo = filter == null ? null : filter.sqlTo();
        String src = filter == null || filter.getSource() == null || filter.getSource().isBlank()
                ? null : filter.getSource().trim();
        if (filter != null && !filter.isEmpty()) {
            log.info("启用元数据过滤：{}", filter.describe());
        }
        List<String> searchQueries = (queries == null || queries.isEmpty() || queries.get(0) == null)
                ? List.of("")
                : queries;
        long start = System.currentTimeMillis();
        long lap = start;
        StringBuilder timing = new StringBuilder();
        RagProperties.Hybrid config = properties.getHybrid();
        String query = searchQueries.get(0);
        List<String> terms = tokenizer.terms(query);
        boolean hybrid = useHybrid(config, mode);
        List<String> recallTerms = recallTermsOf(searchQueries, terms);
        // 向量通道多接受一条"外部向量查询"（HyDE 的假设答案）。它只参与向量召回，
        // 不进关键词通道：假设答案是模型编的陈述句，把它切词后拿去做命中统计，
        // 会让"编出来的词"变成覆盖率分母，覆盖率反而失真。
        List<String> vectorQueries = new ArrayList<>(searchQueries);
        if (extraVectorQuery != null && !extraVectorQuery.isBlank()) {
            vectorQueries.add(extraVectorQuery);
        }
        RagProperties.Summary summaryConfig = properties.getSummary();
        // 摘要通道：块检索之上的粗粒度召回。纯向量基线模式（A/B 用）下不开，
        // 否则基线里混进了第三种信号，对比就没有意义了；{@code mode=nosummary}
        // 用来单独关掉这一路（消融实验），其余链路保持 hybrid 不变
        boolean summaryOn = hybrid && summaryConfig.isEnabled() && !noSummary(mode);

        // 主查询向量只算一次：向量通道与摘要通道都要用同一份。各算一遍在纸面上是并行的，
        // 实际会被 ollama 串行化（同一个模型的两次 embed 请求要排队），实测因此多出 660ms。
        // 做成 future 是为了让它和关键词/IDF 两路同时发出去，而不是把这两路推后 300ms
        CompletableFuture<String> queryVectorFuture = CompletableFuture.supplyAsync(
                () -> PgVectors.toLiteral(embeddingModel.embed(query)), RECALL_POOL);

        CompletableFuture<List<ChunkHit>> vectorFuture = queryVectorFuture.thenApplyAsync(
                vector -> timed(timing, "向量", () -> multiRecall(vectorQueries, config.getRecallK(),
                        dateFrom, dateTo, src, vector)), RECALL_POOL);
        CompletableFuture<List<ChunkHit>> summaryFuture = summaryOn
                ? queryVectorFuture.thenApplyAsync(vector -> timed(timing, "摘要", () -> {
                    try {
                        return summaryRecall(vector, summaryConfig, dateFrom, dateTo, src);
                    } catch (Exception e) {
                        // 表没建、向量为空、pgvector 版本不支持——都只影响这一路召回。
                        // 异常若漏出去会顺着 join() 打断整条检索，表现为"所有问题都答不出来"，
                        // 让一个增强功能具备拖垮主链路的能力是设计错误
                        log.warn("摘要通道不可用，本次跳过（不影响向量与关键词召回）：{}", e.getMessage());
                        return List.of();
                    }
                }), RECALL_POOL)
                : null;
        CompletableFuture<Map<String, Double>> idfFuture = CompletableFuture.supplyAsync(
                () -> timed(timing, "idf", () -> computeIdf(terms, mode)), RECALL_POOL);
        CompletableFuture<List<ChunkHit>> keywordFuture = hybrid && !recallTerms.isEmpty()
                ? CompletableFuture.supplyAsync(() -> timed(timing, "关键词",
                        () -> keywordRecall(recallTerms, config.getKeywordPool(), mode, dateFrom, dateTo, src)),
                RECALL_POOL)
                : null;
        // 标题通道只认用户自己的用词，不认同义词扩展：标题匹配是硬证据，
        // 把一个别名混进去，很容易把标题里恰好含该别名的无关页面捞上来
        CompletableFuture<List<ChunkHit>> titleFuture = hybrid && titleApplies(query, config.getTitle())
                && !terms.isEmpty()
                ? CompletableFuture.supplyAsync(() -> timed(timing, "标题",
                        () -> titleRecall(terms, config, dateFrom, dateTo, src)),
                RECALL_POOL)
                : null;

        // 多路召回：同一问题的不同说法各自取一次近邻，按块 ID 取最高相似度合并
        List<ChunkHit> vectorHits = join(vectorFuture);
        RetrievalTrace.markHits("1.向量召回", vectorHits);

        Map<String, Double> idf = join(idfFuture);

        // 关闭混合检索时退化为纯向量，用于 A/B 对比
        if (!hybrid) {
            return pureVector(vectorHits, terms, idf, query, start);
        }

        // 关键词通道用「原词 + 变体词 + 实体别名」召回，但覆盖率打分仍只用原词，
        // 否则问「一卡通」而文档只写「校园卡」时会被判成漏词，分数反而更低
        List<ChunkHit> keywordHits = keywordFuture == null ? List.of() : join(keywordFuture);
        RetrievalTrace.markHits("2.关键词召回", keywordHits);
        List<ChunkHit> titleHits = titleFuture == null ? List.of() : join(titleFuture);
        RetrievalTrace.markHits("2b.标题召回", titleHits);
        List<ChunkHit> summaryHits = summaryFuture == null ? List.of() : join(summaryFuture);
        RetrievalTrace.markHits("2c.摘要召回", summaryHits);

        Map<Long, RetrievedChunk> pool = mergeChannels(vectorHits, keywordHits, titleHits, summaryHits);
        Map<Long, String> titles = names(docsOf(new ArrayList<>(pool.values())));
        for (RetrievedChunk chunk : pool.values()) {
            chunk.setTitle(DocumentTitle.of(titles.get(chunk.getDocumentId())));
            chunk.setKeywordScore(keywordCoverage(chunk.getContent(), terms, idf));
            chunk.setPhraseScore(phraseScore(chunk.getContent(), terms));
            chunk.setTitleScore(keywordCoverage(chunk.getTitle(), terms, idf));
        }
        lap = lap(timing, "打分", lap);
        // 此时融合分还没算，按向量通道名次排列，仅用于确认目标是否进了候选池
        RetrievalTrace.markChunks("3.两路并集", sorted(pool, Comparator.comparingInt(
                chunk -> chunk.getVectorRank() > 0 ? chunk.getVectorRank() : Integer.MAX_VALUE)));

        fuse(pool, config);
        RetrievalTrace.markChunks("4.RRF融合", sorted(pool, Comparator
                .comparingDouble(RetrievedChunk::getFusedScore).reversed()));
        lap = lap(timing, "融合", lap);

        rerank(pool, query, config);
        RetrievalTrace.markChunks("5.特征重排", sorted(pool, Comparator
                .comparingDouble(RetrievedChunk::getFinalScore).reversed()));
        lap = lap(timing, "特征重排", lap);

        // 神经重排成功就用它的分数覆盖规则分；服务不可用则沿用上面的特征加权
        List<RetrievedChunk> ranked = rankWithModel(pool, query, config, mode);
        boolean reranked = ranked != null;
        if (!reranked) {
            ranked = byScore(pool);
        }
        lap = lap(timing, "神经重排", lap);

        // 同一条通知的历年版本在向量空间里几乎重合，语义排序分不出新旧，只能靠时间收敛
        Map<Long, Document> rankedDocs = docsOf(ranked);
        ranked = TemporalRanker.converge(ranked, names(rankedDocs), publishedYears(rankedDocs),
                query, properties.getTopK(), RetrievedChunk::getFinalScore);
        lap = lap(timing, "时效收敛", lap);
        RetrievalTrace.markChunks("9.最终截断", ranked);

        double topVector = pool.values().stream().mapToDouble(RetrievedChunk::getVectorScore).max().orElse(0d);
        double topCoverage = pool.values().stream().mapToDouble(RetrievedChunk::getKeywordScore).max().orElse(0d);
        long cost = System.currentTimeMillis() - start;

        log.info("混合检索：查询{}条，词项{}，向量召回{}，关键词召回{}（扩展词{}），标题召回{}，摘要召回{}，融合候选{}，神经重排{}，耗时{}ms，分段[{}]",
                searchQueries.size(), terms, vectorHits.size(), keywordHits.size(),
                recallTerms.size() - terms.size(), titleHits.size(), summaryHits.size(), pool.size(),
                reranked ? "启用" : "降级", cost, timing);

        return new RetrievalResult(ranked, cost, vectorHits.size(), keywordHits.size(), summaryHits.size(),
                topVector, topCoverage, terms, true, reranked);
    }

    /**
     * 多查询向量召回：每条语句各查一次，同一分块取最高的余弦相似度。
     * <p>
     * 不用分数相加再平均，是因为不同措辞的相似度分布尺度不同，
     * 平均会把「某一句特别像」的信号稀释掉。
     * <p>
     * 但并集的名次不能只看分数：三路各召回 40 条，并集可能上百条，
     * 而 bge-m3 对任何中文问句都给 0.55~0.78，靠后的条目基本是"语义上沾点边"的噪音。
     * 因此按「被几路共同命中」优先排序——被三条变体同时捞到的块，比只被一条变体的
     * 偶然近邻更可能是真正的答案；共同命中数并列时再退回向量分。
     */
    private List<ChunkHit> multiRecall(List<String> queries, int limit,
                                       String dateFrom, String dateTo, String src,
                                       String primaryVector) {
        if (queries.size() == 1) {
            String vector = primaryVector != null
                    ? primaryVector
                    : PgVectors.toLiteral(embeddingModel.embed(queries.get(0)));
            return chunkSearchMapper.vectorRecall(vector, limit, dateFrom, dateTo, src);
        }
        Map<Long, ChunkHit> merged = new LinkedHashMap<>();
        Map<Long, Integer> votes = new HashMap<>();
        for (int i = 0; i < queries.size(); i++) {
            String query = queries.get(i);
            if (query == null || query.isBlank()) {
                continue;
            }
            // 第一条就是主查询，它的向量已经在入口处算好了（摘要通道要用同一份），
            // 再算一遍等于白花 300ms
            String vector = (i == 0 && primaryVector != null)
                    ? primaryVector
                    : PgVectors.toLiteral(embeddingModel.embed(query));
            for (ChunkHit hit : chunkSearchMapper.vectorRecall(vector, limit, dateFrom, dateTo, src)) {
                merged.merge(hit.getId(), hit, (left, right) -> scoreOf(left) >= scoreOf(right) ? left : right);
                votes.merge(hit.getId(), 1, Integer::sum);
            }
        }
        return merged.values().stream()
                .sorted(Comparator.comparingInt((ChunkHit hit) -> votes.getOrDefault(hit.getId(), 0)).reversed()
                        .thenComparing(Comparator.comparingDouble(HybridRetrievalServiceImpl::scoreOf).reversed()))
                .limit(limit)
                .toList();
    }

    private static double scoreOf(ChunkHit hit) {
        return hit.getScore() == null ? 0d : hit.getScore();
    }

    /**
     * 关键词召回使用的词表：主查询词 + 变体词 + 领域同义词
     */
    private List<String> recallTermsOf(List<String> queries, List<String> primaryTerms) {
        Set<String> union = new java.util.LinkedHashSet<>(primaryTerms);
        for (int i = 1; i < queries.size(); i++) {
            union.addAll(tokenizer.terms(queries.get(i)));
        }
        List<String> merged = new ArrayList<>(union);
        RagProperties.Synonym synonym = properties.getSynonym();
        // 词多的查询靠原词已经召回得动，再补别名只会让「只匹配别名」的块混进候选池
        if (!synonym.isEnabled() || merged.size() > synonym.getMaxTerms()) {
            return merged;
        }
        return TermExpansion.expand(merged, synonym.getMaxExtra());
    }

    /**
     * 从融合结果里取 RRF 名次靠前的若干候选，交给 bge-reranker 做交叉编码重排。
     * <p>
     * 用交叉编码而不是向量相似度，是因为它能同时看到问题和段落，判断"这段话是不是在回答这个问题"，
     * 而向量相似度只比较两个独立编码后的向量。代价是必须逐条推理，所以要先粗筛到 20 条以内。
     *
     * @return 重排后的 topK；未启用或调用失败返回 null，由调用方降级
     */
    private List<RetrievedChunk> rankWithModel(Map<Long, RetrievedChunk> pool, String query,
                                               RagProperties.Hybrid config, String mode) {
        if (!useModel(config, mode) || pool.isEmpty()) {
            return null;
        }
        int configuredPool = config.getRerank().getPoolSize();
        if (leanMode(mode)) {
            // 自适应检索的轻链路：简单问题把重排候选收缩到 liteRerankPool。
            // 神经重排耗时随候选数增长，这一步直接决定短问句的等待时间；
            // 收缩后仍保留足够冗余，防止唯一正确块被挡在重排门外
            configuredPool = Math.min(configuredPool, properties.getAdaptive().getLiteRerankPool());
        }
        int poolSize = Math.max(configuredPool, properties.getTopK());
        int quota = titleApplies(query, config.getTitle()) ? Math.max(0, config.getTitle().getQuota()) : 0;

        // 先按融合分折叠一次：历年同名通知会挤占重排名额，导致最新那版连重排都进不去
        List<RetrievedChunk> fusedOrder = pool.values().stream()
                .sorted(Comparator.comparingDouble(RetrievedChunk::getFusedScore).reversed())
                .collect(Collectors.toList());
        Map<Long, Document> fusedDocs = docsOf(fusedOrder);
        fusedOrder = TemporalRanker.converge(fusedOrder, names(fusedDocs), publishedYears(fusedDocs),
                query, Integer.MAX_VALUE, RetrievedChunk::getFusedScore);
        RetrievalTrace.markChunks("6.候选池时效折叠", fusedOrder);

        // 每篇文档先保一个代表进池。融合分对"只在向量通道排第一、关键词通道没进榜"的文档很苛刻，
        // 若纯按融合分截断，这类文档会被整篇挤掉——而它往往正是标题最对得上问题的那一篇。
        // 去重按归一化标题而不是 documentId：同一份文件被多个栏目各挂一次时，库里是几个不同的
        // documentId，只按 id 去重等于没去重，16 个重排名额会被同一份文件的副本吃掉 4 个。
        Map<Long, String> nameById = names(fusedDocs);
        List<RetrievedChunk> candidates = new ArrayList<>();
        Set<String> seenFamily = new HashSet<>();
        for (RetrievedChunk chunk : fusedOrder) {
            String key = TemporalRanker.titleKey(nameById.get(chunk.getDocumentId()));
            if (key.isEmpty()) {
                // 取不到文件名时退回按文档去重，至少不会把无关块合成一组
                key = "doc:" + chunk.getDocumentId();
            }
            if (seenFamily.add(key)) {
                candidates.add(chunk);
            }
        }
        for (RetrievedChunk chunk : fusedOrder) {
            if (candidates.size() >= poolSize) {
                break;
            }
            if (!candidates.contains(chunk)) {
                candidates.add(chunk);
            }
        }
        if (candidates.size() > poolSize) {
            candidates = new ArrayList<>(candidates.subList(0, poolSize));
        }
        appendTitleCandidates(candidates, pool, nameById, quota);
        appendSummaryCandidates(candidates, pool, nameById, properties.getSummary());
        RetrievalTrace.markChunks("7.标题去重+截断", candidates);

        List<Double> scores = rerankClient.score(query,
                candidates.stream().map(chunk -> rerankInput(chunk, nameById, query, config)).toList());
        if (scores == null) {
            RetrievalTrace.markNote("8.神经重排", "服务不可用，降级到特征加权");
            return null;
        }

        for (int i = 0; i < candidates.size(); i++) {
            double score = scores.get(i);
            RetrievedChunk chunk = candidates.get(i);
            chunk.setRerankScore(score);
            chunk.setFinalScore(withTitleBoost(score, chunk, query, config));
        }
        candidates.sort(Comparator.comparingDouble(RetrievedChunk::getFinalScore).reversed());
        RetrievalTrace.markChunks("8.神经重排", candidates);
        // 不在这里截 topK：同族的旧版本可能占满名额，要让时效收敛先拿到完整候选再决定谁留下
        return candidates;
    }

    /**
     * 交叉编码器只看得到正文，看不到这是哪一篇资料，判断「这段话是否回答了这个问题」时
     * 就少了最硬的一条线索：问「马院有哪些专业」，《城市管理专业介绍》的正文里
     * 一个字都没提「马克思主义学院」，单看正文它和《教育部课程思政指导纲要》没有区别。
     * 把标题拼在正文前面后，同一组候选的分数从 0.41 / 0.13 变成 0.997 / 0.969，
     * 而真正无关的通知从 0.99 掉到 0.03——标题对交叉编码器来说几乎就是「这份资料在讲什么」的标签。
     * <p>
     * 标题在前、正文在后：tokenizer 按 512 token 截断，标题必须落在窗口内。
     */
    private String rerankInput(RetrievedChunk chunk, Map<Long, String> nameById, String query,
                               RagProperties.Hybrid config) {
        String content = chunk.getContent() == null ? "" : chunk.getContent();
        RagProperties.Title setting = config.getTitle();
        if (!setting.isRerankInput()) {
            return content;
        }
        if (setting.isPrefixCatalogOnly() && !catalogQuery(query)) {
            return content;
        }
        String title = DocumentTitle.of(nameById.get(chunk.getDocumentId()));
        return title.isEmpty() ? content : title + "\n" + content;
    }

    /**
     * 给标题命中的文档补几个重排名额。
     * <p>
     * 标题通道不参与 RRF 融合。RRF 的假设是「被多路同时命中更可信」，
     * 而标题通道是另一回事：它只在高覆盖匹配时才出结果，命中面很窄。
     * 一旦让它进 RRF，每篇标题命中的文档都拿着 1/(k+名次) 的名次分去抢固定的十几个重排名额，
     * 正文召回本已排第一的资料会因为只有单路命中而被挤出名单
     * （实测 120 条通用金标 Hit@1 48.3%→41.7%，12 条掉出前五）。
     * <p>
     * 改成补位后，RRF 的排序完全不受影响，标题命中的文档额外占几个位置——
     * 对通用问题最多多算几条无关候选（重排会把它们排到后面），
     * 对名录问题则保证《专业介绍》这类正文里不写自己名字的资料一定能进重排。
     */
    private void appendTitleCandidates(List<RetrievedChunk> candidates, Map<Long, RetrievedChunk> pool,
                                       Map<Long, String> nameById, int quota) {
        if (quota <= 0) {
            return;
        }
        List<RetrievedChunk> byTitle = pool.values().stream()
                .filter(chunk -> chunk.getTitleRank() > 0)
                .sorted(Comparator.comparingInt(RetrievedChunk::getTitleRank))
                .toList();
        // 这里必须按「已入选的候选」重建标题族集合。之前直接复用去重阶段的 seenFamily，
        // 而那个集合收的是**所有**融合候选（94 条）的标题，几乎覆盖全站，
        // 于是每次 add 都返回 false，补位一条也加不进去——功能看着在跑，实际是空转。
        Set<String> kept = new HashSet<>();
        for (RetrievedChunk chunk : candidates) {
            kept.add(familyKey(chunk, nameById));
        }
        int added = 0;
        for (RetrievedChunk chunk : byTitle) {
            if (added >= quota) {
                break;
            }
            if (candidates.contains(chunk)) {
                continue;
            }
            if (kept.add(familyKey(chunk, nameById))) {
                candidates.add(chunk);
                added++;
            }
        }
    }

    private static String familyKey(RetrievedChunk chunk, Map<Long, String> nameById) {
        String key = TemporalRanker.titleKey(nameById.get(chunk.getDocumentId()));
        return key.isEmpty() ? "doc:" + chunk.getDocumentId() : key;
    }

    /**
     * 给摘要通道命中的文档补几个重排名额。
     * <p>
     * 为什么不能只靠 RRF：融合池本身有 100 条上下（向量 40 + 关键词 60），
     * 摘要通道那 16 条的名次分只能让它们从"没进池"变成"池里排第 60"，
     * 而重排只取前 16 名——文档整体对题、单块却不像的那一篇，永远轮不到。
     * 这和标题通道（5.12 节）遇到的是同一个问题，解法也照抄：不抢融合名次，额外占名额。
     * <p>
     * 与标题补位的两点不同：
     * <ul>
     *   <li>按 {@code summaryRank} 取（摘要通道内部已按文档相似度降序，同一篇文档的块相邻）；</li>
     *   <li>去重按文档 id 而不是标题族——同一份文件的 7 个副本在摘要层是 7 条记录，
     *       但它们各自的块内容不同，去重按族会把真正不同版本的段落也一起挤掉。</li>
     * </ul>
     */
    private void appendSummaryCandidates(List<RetrievedChunk> candidates, Map<Long, RetrievedChunk> pool,
                                         Map<Long, String> nameById, RagProperties.Summary config) {
        if (!config.isEnabled() || config.getQuota() <= 0) {
            return;
        }
        List<RetrievedChunk> bySummary = pool.values().stream()
                .filter(chunk -> chunk.getSummaryRank() > 0)
                .sorted(Comparator.comparingInt(RetrievedChunk::getSummaryRank))
                .toList();
        Set<Long> keptDocs = new HashSet<>();
        for (RetrievedChunk chunk : candidates) {
            keptDocs.add(chunk.getDocumentId());
        }
        int added = 0;
        for (RetrievedChunk chunk : bySummary) {
            if (added >= config.getQuota()) {
                break;
            }
            if (candidates.contains(chunk) || !keptDocs.add(chunk.getDocumentId())) {
                continue;
            }
            candidates.add(chunk);
            added++;
        }
        if (added > 0) {
            RetrievalTrace.markNote("7b.摘要补位", "补入 " + added + " 条文档级候选");
        }
    }

    private List<RetrievedChunk> byScore(Map<Long, RetrievedChunk> pool) {
        return pool.values().stream()
                .sorted(Comparator.comparingDouble(RetrievedChunk::getFinalScore).reversed()
                        .thenComparing(Comparator.comparingDouble(RetrievedChunk::getVectorScore).reversed()))
                .collect(Collectors.toList());
    }

    /**
     * 按给定顺序把候选池摊平成列表，只供链路打点使用
     */
    private List<RetrievedChunk> sorted(Map<Long, RetrievedChunk> pool,
                                        Comparator<RetrievedChunk> order) {
        List<RetrievedChunk> ordered = new ArrayList<>(pool.values());
        ordered.sort(order);
        return ordered;
    }

    /**
     * 取候选块对应的文档记录。标题通道、补位去重、时效收敛都要用，
     * 一次查回来分发，避免同一批 id 反复 select。
     */
    private Map<Long, Document> docsOf(List<RetrievedChunk> chunks) {
        List<Long> ids = chunks.stream()
                .map(RetrievedChunk::getDocumentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return documentMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Document::getId, document -> document, (a, b) -> a));
    }

    /**
     * documentId → 文件名。取不到名字的块不放进 map，调用方按 null 处理
     */
    private static Map<Long, String> names(Map<Long, Document> docs) {
        return docs.values().stream()
                .filter(document -> document.getFilename() != null)
                .collect(Collectors.toMap(Document::getId, Document::getFilename, (a, b) -> a));
    }

    /**
     * documentId → 发文年份。
     * <p>
     * 只有从正文里抽出过明确日期（`发布…2024-05-20`）的文档才在这里，
     * 其余文档不出现在 map 里，时效收敛会退回「文件名年份 → 正文最大年份」的猜法。
     * 之所以要这个权威值：文件名里的年份常常是届次（`2024届毕业生…`），
     * 正文里的最大年份常常是「2025级新生」，两者都可能把旧通知当新的留下。
     */
    private static Map<Long, Integer> publishedYears(Map<Long, Document> docs) {
        return docs.values().stream()
                .filter(document -> document.getPublishedAt() != null)
                .collect(Collectors.toMap(Document::getId,
                        document -> document.getPublishedAt().getYear(), (a, b) -> a));
    }

    /**
     * 显式指定 vector / hybrid 时视为在做基线对比，不启用神经重排；
     * 未指定时按配置决定。
     */
    private boolean useModel(RagProperties.Hybrid config, String mode) {
        if (mode != null && !mode.isBlank()) {
            String normalized = mode.toLowerCase();
            if (normalized.equals("rerank") || normalized.equals("neural")) {
                return config.getRerank().isModelEnabled();
            }
            if (normalized.equals("vector") || normalized.equals("pure") || normalized.equals("embedding")
                    || normalized.equals("hybrid") || normalized.equals("mix")) {
                return false;
            }
        }
        return config.getRerank().isModelEnabled();
    }

    // ------------------------------------------------------------------
    // 召回结果合并
    // ------------------------------------------------------------------

    /**
     * 请求参数优先级高于配置，方便同一个进程内跑两组对比实验
     */
    private boolean useHybrid(RagProperties.Hybrid config, String mode) {
        if (mode == null || mode.isBlank()) {
            return config.isEnabled();
        }
        return switch (mode.toLowerCase()) {
            case "vector", "pure", "embedding" -> false;
            case "hybrid", "mix" -> true;
            default -> config.isEnabled();
        };
    }

    /**
     * 关键词通道是否走倒排索引。
     * <p>
     * 也可以从请求参数强指定，便于同一份 gold set 上 A/B：
     * {@code retrievalMode=tsvector} 走索引版，{@code retrievalMode=position} 走子串版，
     * 其余取值按配置。
     */
    /**
     * 是否显式关掉摘要通道：{@code mode=nosummary} 时其余链路保持混合检索，只少这一路。
     * <p>
     * 消融实验需要"只改一个变量"：如果没有这个取值，测摘要通道的贡献就只能去改配置重启，
     * 那样两次实验的模型加载、缓存状态都不一样，差异说不清是谁带来的。
     */
    private static boolean noSummary(String mode) {
        if (mode == null || mode.isBlank()) {
            return false;
        }
        String normalized = mode.trim().toLowerCase();
        return normalized.equals("nosummary") || normalized.equals("nosum") || normalized.equals("no-summary");
    }

    /**
     * 轻链路模式：简单问题用。当前与「关摘要通道」同义——摘要通道是文档级粗筛，
     * 单点事实问题用块级召回就够；同时收缩重排候选池。留成独立方法是为了以后
     * 轻链路再加别的降耗手段时，判定点只有这一处。
     */
    private static boolean leanMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return false;
        }
        String normalized = mode.trim().toLowerCase();
        return normalized.equals("lean") || normalized.equals("lite") || noSummary(normalized);
    }

    private boolean useTsvIndex(RagProperties.Hybrid config, String mode) {
        if (mode != null) {
            String normalized = mode.trim().toLowerCase();
            if (normalized.equals("tsvector") || normalized.equals("tsv") || normalized.equals("index")) {
                return true;
            }
            if (normalized.equals("position") || normalized.equals("substring")) {
                return false;
            }
        }
        return "tsvector".equalsIgnoreCase(config.getKeywordMode());
    }

    private boolean useTsvIndex(RagProperties.Hybrid config) {
        return useTsvIndex(config, null);
    }

    /**
     * 关键词召回，两种实现二选一。
     * <p>
     * 倒排索引版要求 content_tsv 已经回填；没回填时它会返回空列表，
     * 这时混合检索会退化成「向量 + 空关键词通道」，指标看起来像"重排坏了"。
     * 所以这里做一次空结果兜底：宁可多扫 360ms，也不要静默丢掉一整路召回。
     */
    private List<ChunkHit> keywordRecall(List<String> recallTerms, int limit, String mode,
                                         String dateFrom, String dateTo, String src) {
        RagProperties.Hybrid config = properties.getHybrid();
        if (useTsvIndex(config, mode)) {
            // 过滤条件必须一并传入：这条通道此前漏了 dateFrom/dateTo/src，
            // 用户勾选「只看 2024 年」时向量通道过滤了、关键词通道没过滤，
            // 关键词命中仍能把 2019 年的通知顶上来，UI 上的过滤等于失效
            List<ChunkHit> hits = chunkSearchMapper.keywordRecallTsv(
                    tokenizer.toTsQuery(recallTerms), limit, dateFrom, dateTo, src);
            if (!hits.isEmpty()) {
                return hits;
            }
            log.warn("倒排索引召回为空（content_tsv 可能未回填），本次退回子串匹配");
        }
        return chunkSearchMapper.keywordRecall(toJsonArray(recallTerms), limit, dateFrom, dateTo, src);
    }

    /**
     * 标题通道：查询词命中文档标题的，把该文档开头几个块直接放进候选池。
     * <p>
     * 门槛按查询词数量折算（默认七成）：一个词都不限就等于把「学院」这种泛词
     * 命中的全站资料都捞进来；要求全中又太严，标题里往往不会出现「哪个」「多少」这类词。
     */
    /**
     * 这条查询是不是「名录类」：问的是「某单位有哪些 X」或「某份资料讲什么」。
     */
    private static boolean catalogQuery(String query) {
        return query != null && CATALOG_QUERY.matcher(query).find();
    }

    /**
     * 标题信号是否对这条查询生效：总开关打开，且（默认）只对名录类问句生效。
     */
    private static boolean titleApplies(String query, RagProperties.Title title) {
        return title.isEnabled() && (!title.isCatalogOnly() || catalogQuery(query));
    }

    private List<ChunkHit> titleRecall(List<String> terms, RagProperties.Hybrid config,
                                       String dateFrom, String dateTo, String src) {
        RagProperties.Title title = config.getTitle();
        int minHits = Math.max(1, (int) Math.ceil(terms.size() * title.getMinCoverage()));
        int perDoc = Math.max(1, title.getPerDoc());
        // 只有先按标题挑出少数几篇文档，再去取它们的分块，才能把耗时压住：
        // 反过来（先连表再按命中数排序截断）要对命中的几百篇文档逐篇取块，实测 617ms→19ms
        int docLimit = Math.max(1, title.getPool() / perDoc);
        return chunkSearchMapper.titleRecall(toJsonArray(terms), minHits, docLimit, perDoc,
                dateFrom, dateTo, src);
    }

    /**
     * 摘要通道：先用文档摘要向量粗筛几篇文档，再回到每篇文档内部取最相近的块。
     * <p>
     * 与标题通道不同，这一路参与 RRF 融合——标题通道只在名录类问句上开、命中面极窄，
     * 让它进 RRF 会抢走固定名额；摘要通道对任何问句都返回同一量级的候选（8 篇 × 2 块），
     * 命中面与向量通道相当，属于"另一路独立证据"，进融合才符合 RRF 的假设。
     * 权重单独配得低一些（默认 0.8），因为它只证明文档对题，不证明这一块对题。
     */
    private List<ChunkHit> summaryRecall(String queryVector, RagProperties.Summary config,
                                         String dateFrom, String dateTo, String src) {
        if (queryVector == null || queryVector.isBlank()) {
            return List.of();
        }
        return chunkSearchMapper.summaryRecall(
                queryVector,
                Math.max(1, config.getDocK()),
                Math.max(1, config.getPerDoc()),
                Math.max(0d, 1 - config.getMinScore()),
                dateFrom, dateTo, src);
    }


    private Map<Long, RetrievedChunk> mergeChannels(List<ChunkHit> vectorHits, List<ChunkHit> keywordHits,
                                                   List<ChunkHit> titleHits, List<ChunkHit> summaryHits) {
        Map<Long, RetrievedChunk> pool = new LinkedHashMap<>();

        int rank = 0;
        for (ChunkHit hit : vectorHits) {
            rank++;
            RetrievedChunk chunk = pool.computeIfAbsent(hit.getId(), id -> fromHit(hit));
            chunk.setVectorScore(hit.getScore() == null ? 0d : hit.getScore());
            chunk.setVectorRank(rank);
        }

        rank = 0;
        for (ChunkHit hit : keywordHits) {
            rank++;
            RetrievedChunk chunk = pool.computeIfAbsent(hit.getId(), id -> fromHit(hit));
            chunk.setKeywordRank(rank);
        }

        rank = 0;
        for (ChunkHit hit : titleHits) {
            rank++;
            RetrievedChunk chunk = pool.computeIfAbsent(hit.getId(), id -> fromHit(hit));
            chunk.setTitleRank(rank);
        }

        rank = 0;
        for (ChunkHit hit : summaryHits) {
            rank++;
            RetrievedChunk chunk = pool.computeIfAbsent(hit.getId(), id -> fromHit(hit));
            chunk.setSummaryRank(rank);
            chunk.setSummaryScore(hit.getScore() == null ? 0d : hit.getScore());
        }
        return pool;
    }

    private RetrievedChunk fromHit(ChunkHit hit) {
        RetrievedChunk chunk = new RetrievedChunk();
        chunk.setChunkId(hit.getId());
        chunk.setDocumentId(hit.getDocumentId());
        chunk.setContent(hit.getContent());
        chunk.setPageNum(hit.getPageNum());
        return chunk;
    }

    // ------------------------------------------------------------------
    // 融合与重排
    // ------------------------------------------------------------------

    /**
     * RRF：score = Σ weight / (k + rank)，只依赖名次，天然抹平两路分值的量纲差异
     */
    private void fuse(Map<Long, RetrievedChunk> pool, RagProperties.Hybrid config) {
        int k = config.getRrfK();
        // 摘要通道的权重来自 rag.summary.weight（当前 0.8，即参与融合）。
        // 早期实验曾设 0：16 条候选丢进 100 条的融合池改变不了前 16 名的构成。
        // 现在保留小权重是为了让「文档级对题」在向量与关键词都没命中时仍能带进候选，
        // 真正的补位配额由 rag.summary.quota 控制（当前 0）。
        double summaryWeight = properties.getSummary().isEnabled() ? properties.getSummary().getWeight() : 0;
        for (RetrievedChunk chunk : pool.values()) {
            double score = 0;
            if (chunk.getVectorRank() > 0) {
                score += config.getWeightVector() / (k + chunk.getVectorRank());
            }
            if (chunk.getKeywordRank() > 0) {
                score += config.getWeightKeyword() / (k + chunk.getKeywordRank());
            }
            if (chunk.getSummaryRank() > 0) {
                score += summaryWeight / (k + chunk.getSummaryRank());
            }
            chunk.setFusedScore(score);
        }
    }

    /**
     * 特征加权重排，三个特征都落在 0~1，权重之和为 1，最终分可直接解释；
     * 标题覆盖率再按 {@code (1 + titleBoost × 覆盖率)} 乘性加成，不改动这三个权重之间的配比
     */
    private void rerank(Map<Long, RetrievedChunk> pool, String query, RagProperties.Hybrid config) {
        RagProperties.Rerank weights = config.getRerank();
        for (RetrievedChunk chunk : pool.values()) {
            double score = weights.getWeightVector() * chunk.getVectorScore()
                    + weights.getWeightCoverage() * chunk.getKeywordScore()
                    + weights.getWeightPhrase() * chunk.getPhraseScore();
            chunk.setFinalScore(withTitleBoost(score, chunk, query, config));
        }
    }

    /**
     * 标题加成。标题全中时乘以 {@code 1 + titleBoost}，标题完全不中则保持原分。
     */
    private static double withTitleBoost(double score, RetrievedChunk chunk, String query,
                                         RagProperties.Hybrid config) {
        RagProperties.Title title = config.getTitle();
        if (!titleApplies(query, title) || title.getBoost() <= 0) {
            return score;
        }
        return score * (1 + title.getBoost() * chunk.getTitleScore());
    }

    private RetrievalResult pureVector(List<ChunkHit> vectorHits, List<String> terms,
                                       Map<String, Double> idf, String query, long start) {
        List<RetrievedChunk> chunks = new ArrayList<>();
        int rank = 0;
        for (ChunkHit hit : vectorHits) {
            rank++;
            RetrievedChunk chunk = fromHit(hit);
            chunk.setVectorScore(hit.getScore() == null ? 0d : hit.getScore());
            chunk.setVectorRank(rank);
            chunk.setFusedScore(chunk.getVectorScore());
            chunk.setFinalScore(chunk.getVectorScore());
            chunks.add(chunk);
        }
        chunks.sort(Comparator.comparingDouble(RetrievedChunk::getFinalScore).reversed());
        Map<Long, Document> plainDocs = docsOf(chunks);
        List<RetrievedChunk> top = TemporalRanker.converge(chunks, names(plainDocs),
                publishedYears(plainDocs), query, properties.getTopK(), RetrievedChunk::getFinalScore);

        double topVector = chunks.stream().mapToDouble(RetrievedChunk::getVectorScore).max().orElse(0d);
        double topCoverage = chunks.stream()
                .mapToDouble(c -> keywordCoverage(c.getContent(), terms, idf))
                .max().orElse(0d);
        long cost = System.currentTimeMillis() - start;

        log.info("纯向量检索：词项{}，召回{}，耗时{}ms", terms, vectorHits.size(), cost);
        return new RetrievalResult(top, cost, vectorHits.size(), 0, 0, topVector, topCoverage, terms, false, false);
    }

    // ------------------------------------------------------------------
    // 关键词打分
    // ------------------------------------------------------------------

    /**
     * 计算查询词的 IDF。
     * <p>
     * 「奖学金」这类词在几乎每个块里都有，区分度低；「家庭经济困难」只在少数块出现，
     * 含它的块更应该被排到前面。没有 IDF 时，目录型摘要块会把正文块压下去。
     * <p>
     * 库里完全没出现的词按最大 IDF 计入，保证知识库未覆盖的概念仍然会拉低覆盖率。
     */
    private Map<String, Double> computeIdf(List<String> terms, String mode) {
        if (terms.isEmpty()) {
            return Map.of();
        }
        long total = Math.max(searchableCount(), 1L);

        // 先看缓存：同一个词在两次重建索引之间 df 是常数，而「申请」「材料」「时间」
        // 这类词几乎每个问题都会用到。命中就不必再让数据库把 10 万分块顺序扫一遍。
        Map<String, Long> frequency = new HashMap<>();
        List<String> missing = new ArrayList<>();
        int ttl = properties.getCache().getRetrievalTtlSeconds();
        for (String term : terms) {
            Integer cached = queryCache.getDf(term);
            if (cached != null) {
                frequency.put(term, cached.longValue());
            } else if (!missing.contains(term)) {
                missing.add(term);
            }
        }

        if (!missing.isEmpty()) {
            Map<String, Long> fetched = new HashMap<>();
            if (useTsvIndex(properties.getHybrid(), mode)) {
                // 倒排索引版逐词查：GIN 按词项组织，一个 query 一次索引定位
                for (String term : missing) {
                    fetched.put(term, chunkSearchMapper.termDocFrequencyTsv(term + ":*"));
                }
            } else {
                for (Map<String, Object> row : chunkSearchMapper.termDocFrequency(toJsonArray(missing))) {
                    Object term = row.get("term");
                    Object df = row.get("df");
                    if (term != null && df != null) {
                        fetched.put(term.toString(), Long.parseLong(df.toString()));
                    }
                }
            }
            // 没查到的词要按 0 缓存，否则「库里根本没有这个词」每次都会重新跑一遍全表扫描；
            // 真有人把词补进知识库时，写操作会清空整个缓存，不会读到过期的 0。
            for (String term : missing) {
                long df = fetched.getOrDefault(term, 0L);
                frequency.put(term, df);
                queryCache.putDf(term, (int) Math.min(df, Integer.MAX_VALUE), ttl);
            }
        }

        Map<String, Double> idf = new HashMap<>();
        for (String term : terms) {
            long df = frequency.getOrDefault(term, 0L);
            idf.put(term, Math.log(1 + (total - df + 0.5) / (df + 0.5)));
        }
        return idf;
    }

    /**
     * 加权词项覆盖率：命中词按 IDF 与词长加权，词频做饱和处理
     */
    private double keywordCoverage(String content, List<String> terms, Map<String, Double> idf) {
        if (content == null || terms.isEmpty()) {
            return 0;
        }
        String text = content.toLowerCase();

        double hitWeight = 0;
        double totalWeight = 0;
        for (String term : terms) {
            double weight = idf.getOrDefault(term, 1.0)
                    * (term.length() >= 3 ? LONG_TERM_BONUS : 1.0);
            totalWeight += weight;

            int frequency = countOccurrences(text, term);
            if (frequency > 0) {
                hitWeight += weight * (frequency / (frequency + TF_SATURATION));
            }
        }
        return totalWeight == 0 ? 0 : hitWeight / totalWeight;
    }

    /**
     * 相邻词共现比例：近似判断查询短语是否被原文完整覆盖，比单字覆盖率更能区分「词都在但语序散」
     */
    private double phraseScore(String content, List<String> terms) {
        if (content == null || terms.size() < 2) {
            return 0;
        }
        String compact = content.replaceAll("\\s+", "");
        int pairs = 0;
        int matched = 0;
        for (int i = 0; i < terms.size() - 1; i++) {
            pairs++;
            if (nearby(compact, terms.get(i), terms.get(i + 1))) {
                matched++;
            }
        }
        return pairs == 0 ? 0 : (double) matched / pairs;
    }

    private boolean nearby(String text, String first, String second) {
        int from = text.indexOf(first);
        while (from >= 0) {
            int afterFirst = from + first.length();
            for (int gap = 0; gap <= PHRASE_GAP; gap++) {
                int pos = afterFirst + gap;
                if (pos + second.length() <= text.length() && text.startsWith(second, pos)) {
                    return true;
                }
            }
            from = text.indexOf(first, from + 1);
        }
        return false;
    }

    private int countOccurrences(String text, String term) {
        int count = 0;
        int from = text.indexOf(term);
        while (from >= 0) {
            count++;
            from = text.indexOf(term, from + term.length());
        }
        return count;
    }

    // ------------------------------------------------------------------
    // 字面量转换
    // ------------------------------------------------------------------

    private String toJsonArray(List<String> terms) {
        return terms.stream()
                .map(term -> "\"" + term + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    /**
     * 可检索分块总数。
     * <p>
     * 要关联 documents 过滤「已通过 + 未删除」，十万级分块上是一次 150ms 左右的全表计数，
     * 而这个数对每次问答都是同一个——只有知识库变更才变。因此按 300 秒缓存，
     * 知识库的写操作会清空整个缓存，不会读到旧值。
     */
    private int searchableCount() {
        Integer cached = queryCache.getStat("searchable");
        if (cached != null) {
            return cached;
        }
        int total = (int) Math.min(chunkSearchMapper.countSearchable(), Integer.MAX_VALUE);
        queryCache.putStat("searchable", total, properties.getCache().getRetrievalTtlSeconds());
        return total;
    }

    /**
     * 等待并行召回的一段结果，并把受检异常转成运行时异常。
     * <p>
     * 超时上限 30 秒：向量召回依赖 embedding HTTP 调用，而 Spring AI 的 Ollama 客户端
     * 没有配置读超时——Ollama 一旦挂起（模型加载卡死、WSL 内存抖动，手册里记过的真实故障），
     * {@code future.get()} 无超时会把 Tomcat 工作线程无限期钉住。
     * 30 秒足够覆盖正常 embedding（百毫秒级）+ 加载慢的情况，又不至于无限等。
     */
    private static <T> T join(CompletableFuture<T> future) {
        try {
            return future.get(RECALL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new IllegalStateException("召回超时（" + RECALL_TIMEOUT_SECONDS + "s），请稍后重试");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("召回被中断", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("召回失败", cause);
        }
    }

    /**
     * 把一段召回任务的自身耗时记进分段日志。
     * <p>
     * 并行之后「先后顺序」不再代表耗时分布，必须让每路自己报，否则日志里只有
     * 主线程等待的时间，看不出到底是哪一路慢。
     */
    private static <T> T timed(StringBuilder timing, String name, Supplier<T> task) {
        long from = System.currentTimeMillis();
        try {
            return task.get();
        } finally {
            long cost = System.currentTimeMillis() - from;
            synchronized (timing) {
                if (timing.length() > 0) {
                    timing.append('，');
                }
                timing.append(name).append(' ').append(cost).append("ms");
            }
        }
    }

    /**
     * 记录从上一段到当前的耗时，返回当前时间作为下一段的起点。
     * <p>
     * 只为了把「哪一段慢」写进日志：之前一直按 10 秒的整段耗时去猜瓶颈，
     * 猜了两轮都猜错——先怪交叉编码重排，实测才发现是关键词通道的全表扫描。
     */
    private static long lap(StringBuilder timing, String name, long from) {
        long now = System.currentTimeMillis();
        synchronized (timing) {
            if (timing.length() > 0) {
                timing.append('，');
            }
            timing.append(name).append(' ').append(now - from).append("ms");
        }
        return now;
    }
}
