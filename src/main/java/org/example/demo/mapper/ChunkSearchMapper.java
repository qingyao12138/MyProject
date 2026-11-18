package org.example.demo.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.example.demo.vo.ChunkHit;

import java.util.List;
import java.util.Map;

/**
 * 混合检索底层的两路召回 SQL。
 * <p>
 * 向量召回依赖 HNSW 索引；关键词召回走 {@code content_tsv} 的 tsvector 倒排索引，
 * 索引未回填时自动回退到 {@code position()} 子串匹配。
 * <p>
 * （早期版本用 pg_trgm 支撑 {@code LIKE '%词%'}，但中文两字词没有完整三元组，
 * 索引会退化成全表扫描；相关索引已废弃，见 migrate-v10。）
 */
@Mapper
public interface ChunkSearchMapper {

    /**
     * 向量召回：按余弦距离升序取前 limit 条
     * <p>
     * 只召回已审核通过且未删除的文档，未通过审核的资料不进入检索。
     * <p>
     * 元数据过滤（年份/来源）用 &lt;script&gt; 动态拼接在 documents JOIN 上：
     * 过滤跟着 JOIN 走，召回在过滤后的子集内进行，而不是召回后再丢弃——
     * 后者会让 topK 名额被不满足条件的块白白占掉。
     * <p>
     * <b>已知限制</b>：HNSW 索引在带 WHERE 过滤时可能返回少于 limit 的候选。
     * pgvector 的迭代式扫描（{@code hnsw.iterative_scan}）要到 0.8.0 才提供且默认关闭，
     * 本项目未显式开启。过滤条件越严格，向量通道拿回的候选越少，
     * 此时靠关键词通道与摘要通道补位；三条通道都空才会拒答。
     *
     * @param vector    pgvector 字面量，形如 [0.1,0.2,...]
     * @param dateFrom  发布时间下界字面量（yyyy-01-01），null 表示不过滤
     * @param dateTo    发布时间上界（开区间，yyyy+1-01-01），null 表示不过滤
     * @param src       来源精确匹配，null 表示不过滤
     */
    @Select("""
            <script>
            SELECT dc.id,
                   dc.document_id,
                   dc.content,
                   dc.page_num,
                   1 - (dc.embedding &lt;=&gt; #{vector}::vector) AS score
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            <if test="dateFrom != null"> AND d.published_at &gt;= #{dateFrom}::date </if>
            <if test="dateTo != null"> AND d.published_at &lt; #{dateTo}::date </if>
            <if test="src != null"> AND d.source = #{src} </if>
            WHERE dc.embedding IS NOT NULL
            ORDER BY dc.embedding &lt;=&gt; #{vector}::vector
            LIMIT #{limit}
            </script>
            """)
    List<ChunkHit> vectorRecall(@Param("vector") String vector, @Param("limit") int limit,
                                @Param("dateFrom") String dateFrom,
                                @Param("dateTo") String dateTo,
                                @Param("src") String src);

    /**
     * 关键词召回：统计每个分块命中的查询词个数，命中越多越靠前
     * <p>
     * 中文没有空格分隔，tsvector 无法直接分词，原本用 pg_trgm 索引支撑 {@code LIKE '%词%'}。
     * 实测这条路走不通：pg_trgm 索引的是三元组，而中文分词出来的绝大多数是两个字（时间、开放、借阅），
     * 两字词没有完整三元组可用，索引直接退化成全表顺序扫描——10.9 万分块 × 5 个词，
     * 单次 2.7 秒，占整个检索耗时的一大半。
     * <p>
     * 改成 {@code position(term in content)}（即 strpos）后是 0.4 秒，5 倍多的差距：
     * {@code ILIKE} 走的是带大小写折叠的匹配器，对中文正文纯属白花时间。
     * 大小写只对英文字母有意义，所以用 CASE 短路：命中就直接返回，
     * 没命中且词里确实有大写字母时才付出 lower() 的代价（中文词永远走不到那一步）。
     *
     * @param termsJson 查询词数组的 JSON 字面量
     */
    @Select("""
            <script>
            SELECT dc.id,
                   dc.document_id,
                   dc.content,
                   dc.page_num,
                   hit.hits AS score
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            <if test="dateFrom != null"> AND d.published_at &gt;= #{dateFrom}::date </if>
            <if test="dateTo != null"> AND d.published_at &lt; #{dateTo}::date </if>
            <if test="src != null"> AND d.source = #{src} </if>
            CROSS JOIN LATERAL (
                SELECT count(*) AS hits
                FROM jsonb_array_elements_text(#{termsJson}::jsonb) AS t(term)
                WHERE CASE
                          WHEN position(t.term in dc.content) &gt; 0 THEN true
                          WHEN t.term ~ '[A-Z]' THEN position(lower(t.term) in lower(dc.content)) &gt; 0
                          ELSE false
                      END
            ) hit
            WHERE hit.hits &gt; 0
            ORDER BY hit.hits DESC, length(dc.content) ASC, dc.id ASC
            LIMIT #{limit}
            </script>
            """)
    List<ChunkHit> keywordRecall(@Param("termsJson") String termsJson, @Param("limit") int limit,
                                 @Param("dateFrom") String dateFrom,
                                 @Param("dateTo") String dateTo,
                                 @Param("src") String src);

    /**
     * 标题通道召回：拿查询词去匹配文档标题（文件名），命中后取该文档开头的若干分块。
     * <p>
     * 为什么需要单独一路：正文分块里通常不写自己的标题。学院官网的《城市管理专业介绍》
     * 正文从「培养目标：本专业培养……」开始，全文没有「马克思主义学院」六个字，
     * 于是问「马院有哪些专业」时，向量通道按语义相似度把它排到几十名开外，
     * 关键词通道按词频又被长篇通知挤掉——两路都召不回来。
     * 而它的标题恰恰是「马克思主义学院 城市管理专业介绍」，是这条信息最集中的地方。
     * <p>
     * 匹配放在 documents 表上扫（2 万条短字符串，十几毫秒），不碰 content，
     * 所以代价远低于给 11 万分块重建一套带标题的倒排索引。
     * <p>
     * 每篇只取开头几个块：标题命中的文档，答案几乎都出现在开头（标题、导语、第一条），
     * 全量取会把长篇附件的几十个块灌进候选池。
     * <p>
     * 外层排序必须复刻内层的「命中词数 → 文件名长度」两级规则，不能只按 doc_id 排。
     * 内层用这两级规则挑出 12 篇文档，外层若改用 doc_id 排序，这个名次就丢了：
     * 《教育科学学院_专业设置》（id 34352、长度 24、命中 4 词，实为第一）会因为是本轮
     * id 最大的一篇排到最后，补位名额（8 个）根本轮不到它——功能看着正常，答案永远差一名。
     * 也不能用 row_number() 带出名次：窗口函数会在 LIMIT 之前物化全部匹配行，
     * 同一查询从 20ms 涨到 285ms。把 length(filename) 一起带出来重排是最便宜的等价写法。
     *
     * @param termsJson 查询词数组的 JSON 字面量
     * @param minHits   至少要命中几个词，由调用方按查询词数量折算，防止「学院」这种泛词把整站捞进来
     * @param docLimit  最多命中几篇文档
     * @param perDoc    每篇文档取几个分块
     */
    @Select("""
            <script>
            WITH matched AS (
                SELECT d.id AS doc_id, hit.hits, length(d.filename) AS name_len
                FROM documents d
                CROSS JOIN LATERAL (
                    SELECT count(*) AS hits
                    FROM jsonb_array_elements_text(#{termsJson}::jsonb) AS t(term)
                    WHERE position(t.term in d.filename) &gt; 0
                ) hit
                WHERE d.status = 1 AND d.deleted = 0
                <if test="dateFrom != null"> AND d.published_at &gt;= #{dateFrom}::date </if>
                <if test="dateTo != null"> AND d.published_at &lt; #{dateTo}::date </if>
                <if test="src != null"> AND d.source = #{src} </if>
                  AND hit.hits &gt;= #{minHits}
                ORDER BY hit.hits DESC, length(d.filename) ASC, d.id ASC
                LIMIT #{docLimit}
            )
            SELECT dc.id,
                   dc.document_id,
                   dc.content,
                   dc.page_num,
                   m.hits AS score
            FROM matched m
            CROSS JOIN LATERAL (
                SELECT id, document_id, content, page_num
                FROM document_chunks
                WHERE document_id = m.doc_id
                ORDER BY id
                LIMIT #{perDoc}
            ) dc
            ORDER BY m.hits DESC, m.name_len ASC, m.doc_id ASC, dc.id ASC
            </script>
            """)
    List<ChunkHit> titleRecall(@Param("termsJson") String termsJson,
                               @Param("minHits") int minHits,
                               @Param("docLimit") int docLimit,
                               @Param("perDoc") int perDoc,
                               @Param("dateFrom") String dateFrom,
                               @Param("dateTo") String dateTo,
                               @Param("src") String src);

    /**
     * 摘要通道召回：先按文档摘要的向量粗筛 N 篇文档，再回到每篇文档内部取与问题最相近的块。
     * <p>
     * 这一路与 {@link #vectorRecall} 的区别不在算不算法向量，而在粒度：
     * 向量通道是"全库块级排序取前 40"，一块只要在全局排到 41 名就永远进不了候选池；
     * 摘要通道是"先判断哪几篇文档对题，再看这几篇里哪块最像"——一篇文档整体对题时，
     * 它内部那个真正回答问题的块即使全局排到 200 名开外，也能被捞回来。
     * <p>
     * 内层 LATERAL 用 {@code ORDER BY embedding <=> 查询向量} 而不是取开头几块：
     * 制度类文件的第一块往往是"关于印发……的通知"，答案在第三条附则里，
     * 取首块等于把文档级召回的意义丢掉一半。每篇只取 {@code perDoc} 块，索引里
     * 走的是「先按文档过滤、再按距离排序」，代价与块总量无关。
     * <p>
     * 门槛 {@code maxDistance} 放在内层：bge-m3 对任何中文问句都能给出 0.4 以上的相似度，
     * 不设门槛这条通道会给每个问题都塞进十几条"沾边"的块。
     * <p>
     * 门槛用**距离**（{@code 1 - 相似度}）而不是相似度：HNSW 索引只认 {@code <=>} 直接参与比较的写法，
     * 写成 {@code 1 - (embedding <=> v) >= 0.55} 之后优化器用不上索引，2 万行要全表扫 80MB 向量。
     *
     * @param vector      查询向量字面量
     * @param docLimit    粗筛文档数
     * @param perDoc      每篇文档取几块
     * @param maxDistance 余弦距离上限（1 - 相似度门槛）
     */
    @Select("""
            <script>
            WITH matched AS (
                SELECT s.document_id, (s.embedding &lt;=&gt; #{vector}::vector) AS distance
                FROM document_summaries s
                JOIN documents d ON d.id = s.document_id AND d.status = 1 AND d.deleted = 0
                <if test="dateFrom != null"> AND d.published_at &gt;= #{dateFrom}::date </if>
                <if test="dateTo != null"> AND d.published_at &lt; #{dateTo}::date </if>
                <if test="src != null"> AND d.source = #{src} </if>
                WHERE s.embedding IS NOT NULL
                  AND (s.embedding &lt;=&gt; #{vector}::vector) &lt;= #{maxDistance}
                ORDER BY s.embedding &lt;=&gt; #{vector}::vector
                LIMIT #{docLimit}
            )
            SELECT dc.id,
                   dc.document_id,
                   dc.content,
                   dc.page_num,
                   1 - m.distance AS score
            FROM matched m
            CROSS JOIN LATERAL (
                SELECT id, document_id, content, page_num
                FROM document_chunks
                WHERE document_id = m.document_id AND embedding IS NOT NULL
                ORDER BY embedding &lt;=&gt; #{vector}::vector
                LIMIT #{perDoc}
            ) dc
            ORDER BY m.distance ASC, dc.id ASC
            </script>
            """)
    List<ChunkHit> summaryRecall(@Param("vector") String vector,
                                 @Param("docLimit") int docLimit,
                                 @Param("perDoc") int perDoc,
                                 @Param("maxDistance") double maxDistance,
                                 @Param("dateFrom") String dateFrom,
                                 @Param("dateTo") String dateTo,
                                 @Param("src") String src);

    /**
     * 参与检索的分块总数，作为 IDF 计算中的文档数
     */
    @Select("""
            SELECT count(*)
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            """)
    long countSearchable();

    /**
     * 各查询词的文档频率（出现在多少个分块里）。
     * <p>
     * 用于 IDF 加权：像「奖学金」这种几乎每个块都有的词区分度低，
     * 而「家庭经济困难」只在少数块出现，含它的块更应该被排到前面。
     * <p>
     * 匹配方式与 {@link #keywordRecall} 保持一致，理由见那里的注释。
     */
    @Select("""
            SELECT t.term AS term, count(*) AS df
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            CROSS JOIN jsonb_array_elements_text(#{termsJson}::jsonb) AS t(term)
            WHERE CASE
                      WHEN position(t.term in dc.content) > 0 THEN true
                      WHEN t.term ~ '[A-Z]' THEN position(lower(t.term) in lower(dc.content)) > 0
                      ELSE false
                  END
            GROUP BY t.term
            """)
    List<Map<String, Object>> termDocFrequency(@Param("termsJson") String termsJson);

    /**
     * 关键词召回（倒排索引版）：走 content_tsv 上的 GIN 索引。
     * <p>
     * 和上面的 {@link #keywordRecall} 是同一件事的两种实现，用于 A/B：
     * <ul>
     *   <li><b>position 版</b>：逐块做子串匹配。中文没有空格，只能靠 {@code position()}
     *       顺序扫全表，9.8 万分块约 360ms；好处是「申请」能命中「申请表」这种词内包含。</li>
     *   <li><b>tsvector 版</b>：入库时 jieba 精确模式切好词写进 content_tsv，
     *       查询时每个词加 {@code :*} 前缀走 GIN 索引，实测 10ms 量级；
     *       排序用 {@code ts_rank_cd}（覆盖密度），比「命中词数」更细。</li>
     * </ul>
     * 索引不存在或没回填时这一路会返回空，所以切换前必须先跑
     * {@code POST /api/knowledge/reindex-terms}。
     *
     * @param tsQuery to_tsquery 的表达式，形如 {@code 校园卡:* & 补办:*}
     */
    @Select("""
            <script>
            SELECT dc.id,
                   dc.document_id,
                   dc.content,
                   dc.page_num,
                   ts_rank_cd(dc.content_tsv, q.query) * 10 AS score
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            <if test="dateFrom != null"> AND d.published_at &gt;= #{dateFrom}::date </if>
            <if test="dateTo != null"> AND d.published_at &lt; #{dateTo}::date </if>
            <if test="src != null"> AND d.source = #{src} </if>
            CROSS JOIN LATERAL (SELECT to_tsquery('simple', #{tsQuery}) AS query) q
            WHERE dc.content_tsv @@ q.query
            ORDER BY score DESC, length(dc.content) ASC, dc.id ASC
            LIMIT #{limit}
            </script>
            """)
    List<ChunkHit> keywordRecallTsv(@Param("tsQuery") String tsQuery, @Param("limit") int limit,
                                    @Param("dateFrom") String dateFrom,
                                    @Param("dateTo") String dateTo,
                                    @Param("src") String src);

    /**
     * 单个词在倒排索引里的文档频率。
     * <p>
     * 逐词查而不是像 position 版那样一条 SQL 统计全部词：GIN 索引按词项组织，
     * 一次一个 query 才能让优化器用上索引；而且上层的 df 缓存本来就是按词存的。
     */
    @Select("""
            SELECT count(*)
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            WHERE dc.content_tsv @@ to_tsquery('simple', #{tsQuery})
            """)
    long termDocFrequencyTsv(@Param("tsQuery") String tsQuery);

    /**
     * 回填用：取一批还没建倒排索引的分块
     */
    @Select("""
            SELECT dc.id, dc.content
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            WHERE dc.content_tsv IS NULL
            ORDER BY dc.id
            LIMIT #{limit}
            """)
    List<ChunkHit> selectMissingTsv(@Param("limit") int limit);

    /**
     * 写入一个分块的倒排索引。
     * <p>
     * 入参是 jieba 切好并用空格连接的词串，由 PostgreSQL 的 simple 配置负责切分与存位置——
     * 索引侧与查询侧必须用同一套分词，否则词项对不上，召回会静默变空。
     */
    @Update("""
            UPDATE document_chunks
            SET content_tsv = to_tsvector('simple', #{text})
            WHERE id = #{id}
            """)
    int updateTsv(@Param("id") Long id, @Param("text") String text);

    /**
     * 还有多少分块没建倒排索引
     */
    @Select("""
            SELECT count(*)
            FROM document_chunks dc
            JOIN documents d ON d.id = dc.document_id AND d.status = 1 AND d.deleted = 0
            WHERE dc.content_tsv IS NULL
            """)
    long countMissingTsv();

    /**
     * 取同一文档内命中块前后若干个相邻块，用于句子窗口扩展。
     * <p>
     * 分块是按文档顺序连续插入的，同一文档内 id 单调递增，因此用 id 区间就能取到
     * 「上一块 / 下一块」。用 id 而不是新建 chunk_index 字段，是为了不动既有表结构——
     * 23000 篇文档、10 万分块重新落库的代价远高于这点近似。
     *
     * @param documentId 文档 ID
     * @param fromId     窗口左边界（含）
     * @param toId       窗口右边界（含）
     */
    @Select("""
            SELECT id,
                   document_id,
                   content,
                   page_num
            FROM document_chunks
            WHERE document_id = #{documentId}
              AND id BETWEEN #{fromId} AND #{toId}
            ORDER BY id
            """)
    List<ChunkHit> selectWindow(@Param("documentId") Long documentId,
                                @Param("fromId") long fromId,
                                @Param("toId") long toId);
}
