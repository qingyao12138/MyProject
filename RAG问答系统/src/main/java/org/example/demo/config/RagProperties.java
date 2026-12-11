package org.example.demo.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 检索参数。
 * <p>
 * 对应 application.yml 中的 rag.* 配置，集中管理便于调参与实验对比。
 */
@Data
@Component
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    /**
     * 最终送给大模型的分块数量
     */
    private int topK = 5;

    // 原 minSimilarity（0.45）已移除：bge-m3 对任何中文问句都给 0.55~0.78，
    // 这个阈值在自己的数据分布上永远触发不了，属于死配置。
    // 拒答判据统一走「召回为空」+ 重排分（见 RagServiceImpl#isLowConfidence）。

    private Hybrid hybrid = new Hybrid();

    /**
     * 短期多轮：取同一会话最近几轮问答拼进 prompt。
     * 原来是写死的 4 轮，多跳追问（问完 A 又问 B 再回头问 A 的细节）会被截断。
     */
    private int historyTurns = 8;

    /**
     * 用户长期记忆
     */
    private Memory memory = new Memory();

    /**
     * 相邻块窗口扩展（句子窗口检索）
     */
    private Window window = new Window();

    /**
     * 查询改写与低置信重检
     */
    private Rewrite rewrite = new Rewrite();

    /**
     * 多意图拆解（一句话问多件事）
     */
    private MultiIntent multiIntent = new MultiIntent();

    /**
     * 领域同义词扩展
     */
    private Synonym synonym = new Synonym();

    /**
     * 查询缓存
     */
    private Cache cache = new Cache();

    /**
     * 扫描件 OCR（Tika 抽不出正文时兜底）
     */
    private Ocr ocr = new Ocr();

    /**
     * 文档摘要索引：块之上的粗粒度召回层
     */
    private Summary summary = new Summary();

    /**
     * HyDE（Hypothetical Document Embeddings）：低置信时的第二道救助
     */
    private Hyde hyde = new Hyde();

    /**
     * 对话模型路由：云端为主，本地兜底
     */
    private Model model = new Model();

    /**
     * 自适应检索：按问题复杂度选择检索深度。
     * <p>
     * 校园问答里大半是「图书馆几点开门」这类单点事实，走完整链路（摘要通道 + 20 条候选
     * 神经重排）属于用牛刀杀鸡；而少数比较/多诉求的长问句才真正需要全套。分级只做规则判定，
     * 不调模型，判错也只影响"多花一点还是少花一点算力"，不会答错。
     */
    private Adaptive adaptive = new Adaptive();

    /**
     * 校园轻量知识图谱（GraphRAG）。作为检索的补充通道：问句里点名的实体，
     * 沿关系边找一跳，把关联事实拼进上下文。查不到就返回空，不影响主链路。
     */
    private Graph graph = new Graph();

    @Data
    public static class Graph {

        /**
         * 总开关。关闭后图谱不参与问答，行为与改造前一致
         */
        private boolean enabled = true;

        /**
         * 一次最多匹配几个实体。多了会把上下文塞满无关边
         */
        private int maxMatched = 6;

        /**
         * 一次最多带出几条关系事实
         */
        private int maxEdges = 16;

        /**
         * 图谱事实拼进上下文的行数上限
         */
        private int maxContextLines = 12;

        /**
         * 可选的结构化数据目录（课表 / 考试 CSV）。容器内默认挂到 /import/student；
         * 目录不存在时只从数据库构图谱（部门、导航、文档归属），不报错。
         */
        private String dataDir = "/import/student";
    }

    @Data
    public static class Adaptive {

        /**
         * 总开关。关闭后所有问题走 MEDIUM，行为与改造前完全一致，便于 A/B
         */
        private boolean enabled = true;

        /**
         * 判为「简单」的字数上限。超过就至少是 MEDIUM。
         * <p>
         * 16 字覆盖「图书馆几点开门」「补办校园卡多少钱」这类单点事实；
         * 再长往往带了限定条件（哪个校区、哪一年、什么情况），需要更全的召回。
         */
        private int simpleMaxChars = 16;

        /**
         * 判为「复杂」的字数下限。到了这个长度，限定条件多，直接上完整链路
         */
        private int complexMinChars = 30;

        /**
         * 简单问题的重排候选池上限。
         * <p>
         * 神经重排是检索里最贵的一段（实测中位 3.3 秒），耗时随候选数增长。
         * 简单问题答案通常就在前几条，把候选从 20 收到 12 能明显缩短等待，
         * 又保留足够的冗余防止唯一正确块被漏掉。
         */
        private int liteRerankPool = 12;
    }

    @Data
    public static class Ocr {

        /**
         * 总开关。关闭后上传扫描件只会入库空内容，用于复现「不报错但没入库」
         */
        private boolean enabled = true;

        /**
         * OCR 服务地址
         */
        private String url = "http://127.0.0.1:8011/ocr";

        /**
         * 超时。一份 20 页的扫描件实测 20~40 秒，留 2 倍余量。
         * 上传是低频写操作，等得起；但也不能无限等，否则连接和线程会被挂死。
         */
        private int timeoutMs = 120000;

        /**
         * 触发阈值：Tika 抽出的正文总字数低于它才认为「没有文字层」。
         * 实测库内正常 PDF 平均 6698 字，残缺的几篇只剩 56~445 字，两档离得很远。
         */
        private int minChars = 500;

        /**
         * 第二条判据：每页平均字数。有些扫描件带一层「第 X 页 共 Y 页」的书签文字，
         * 总字数可能过 500 但正文依然没有，所以再按页数看一眼。
         */
        private int minCharsPerPage = 60;

        // 原 maxPages（50）已移除：全项目零引用的死配置——OCR 实际按文档页数全量处理，
        // 这条上限从来没有生效过。加真正的页数上限需要动解析器与 ocr 服务的协议。
    }

    @Data
    public static class Cache {

        /**
         * 总开关。关闭后每次问答都重新检索、重新生成，用于评测取真实耗时
         */
        private boolean enabled = true;

        /**
         * 检索结果 TTL（秒）。知识库变更会主动清空，这里只兜住「文档被改而没通知」的情况
         */
        private int retrievalTtlSeconds = 300;

        /**
         * 答案 TTL（秒）。比检索短：答案是模型生成的，时效性要求更高，
         * 而且只在「无历史、无记忆、无人称代词」的独立问题上有缓存，
         * 命中面本来就窄，留太久收益也不大
         */
        private int answerTtlSeconds = 180;

        /**
         * 条目上限。一次问答最多产生 16 个候选块，几百条足够覆盖真实问题量级
         */
        private int maxEntries = 256;

        /**
         * 语义缓存开关：字面不同、意思相同的问题复用答案（如「图书馆几点开门」与
         * 「图书馆开放时间」）。需要额外算一次问题向量，但能跳过整条 20 秒的生成链路。
         */
        private boolean semanticEnabled = true;

        /**
         * 语义命中的余弦阈值。0.92 是实测折中：同义改写通常 0.90~0.96，
         * 而「校园卡补办」与「毕业证补办」这类只差主体的问句约 0.80~0.88，不会误配。
         */
        private double semanticThreshold = 0.92;

        /**
         * 语义条目 TTL（秒）。与答案缓存同量级，知识库变更会主动清空
         */
        private int semanticTtlSeconds = 180;

        /**
         * 语义条目上限。每条 1024 维向量约 4KB，512 条约 2MB
         */
        private int semanticMaxEntries = 512;
    }

    @Data
    public static class Window {

        /**
         * 关闭后只用命中块本身，链路退化为此前的固定块检索
         */
        private boolean enabled = true;

        /**
         * 优先用父块补上下文。
         * <p>
         * 打开时命中子块后直接取它所属的父块（整章 / 整段），比「前后各带一块」更完整，
         * 也不会跨章节把下一章的正文拼进来——旧的 ±1 方案会剥掉邻居的章节前缀，
         * 结果是一段冒充本章、实际属于下一章的正文。
         * <p>
         * 关掉后退回 ±1 相邻块，用于 A/B 对照；父块为空（迁移未覆盖到的文档）时也自动退回。
         */
        private boolean parentEnabled = true;

        /**
         * 向前带几块。条文类文档常把「对象」写在上一块、「材料」写在下一块，
         * 只回填一块时经常刚好缺一半
         */
        private int before = 1;

        /**
         * 向后带几块
         */
        private int after = 1;

        /**
         * 单个来源扩展后的字数上限，超过就从最远的邻居开始丢
         */
        private int maxChars = 1200;

        /**
         * 送入大模型的资料正文总预算。
         * <p>
         * 分块上限 400 字、top-k 5 条，极端情况能凑到 2000 字以上，
         * 加上窗口扩展会进一步膨胀，而 qwen2.5 的 num-ctx 只有 4096，
         * 必须给 prompt 模板和历史留出余量。
         */
        private int totalChars = 2600;

        /**
         * 单个来源的保底字数，条目多的时候不能让每条都只剩一小段
         */
        private int minChars = 500;

        /**
         * 单个来源的字数上限，条目少的时候允许给得更足
         */
        private int maxPerSource = 1200;

        /**
         * 整个 prompt 的字数预算，含系统提示、资料正文、对话历史和当前提问。
         * <p>
         * num-ctx 是 4096，显存只剩不到 1G 调不上去。中文在 Qwen 分词器里约 1.5 字/token，
         * 4096 token 约合 5500 字，扣掉生成要占的额度后取 4800 字。
         * 超出预算时 ollama 会静默截断，最先丢的往往是开头的系统提示——
         * 引用规则、时效规则一起失效，比少几轮历史严重得多，所以要主动裁。
         */
        private int promptBudget = 4800;
    }

    @Data
    public static class Rewrite {

        /**
         * 总开关。只在首轮低置信时触发，正常提问不增加任何延迟
         */
        private boolean enabled = true;

        /**
         * 单次改写最多产出几条候选问法（含独立化改写）
         */
        private int variants = 3;

        /**
         * 改写调用的超时时间。超时即放弃改写、沿用首轮结果，不让问答卡住
         */
        private int timeoutMs = 4000;

        /**
         * 触发改写重检的重排分上限。
         * <p>
         * 只看向量分没用：bge-m3 对任何中文问句都能给出 0.55~0.78 的相似度，
         * 0.45 的拒答阈值几乎永不触发（实测「量子计算实验室怎么申请」向量分 0.577，
         * 而正确资料的分数是 0.767，区间完全重叠）。
         * 交叉编码重排能分辨「这段话是不是在回答这个问题」：真正没覆盖时首条只有 0.07，
         * 而命中时通常在 0.9 以上，所以用它当重检信号。
         * 取前三条的最大值而不是首条：正确资料也可能排第二（如「一卡通消磁」命中的是第二条）。
         */
        private double minRerank = 0.25;
    }

    /**
     * 多意图拆解：一句话问了好几件事时，拆成子问题分别召回、逐条作答。
     * <p>
     * 不拆的后果是「答一半」：问「转专业要什么条件，学费怎么算」时，向量只会向两件事的
     * 中间地带靠，召回的资料两件事都不完整，模型又倾向于只答前半句。
     * 检索层本来就支持多查询（改写重检在用），所以拆解只负责「找出子问题」，
     * 召回、融合、重排全部复用现有链路。
     */
    @Data
    public static class MultiIntent {

        /**
         * 总开关
         */
        private boolean enabled = true;

        /**
         * 最多拆几个子问题。超过就截断：3 个已经能覆盖绝大多数复合提问，
         * 再多会让召回池被稀释，反而不如不拆
         */
        private int maxSubQuestions = 3;

        /**
         * 拆解调用超时。它挡在检索前面，超时即按单意图处理，不能让用户等
         */
        private int timeoutMs = 3000;
    }

    @Data
    public static class Synonym {

        /**
         * 是否启用同义词扩展。只作用于关键词召回通道
         */
        private boolean enabled = true;

        /**
         * 最多补充几个等价说法
         */
        private int maxExtra = 6;

        /**
         * 只在查询词不超过这个数量时才做别名补全。
         * <p>
         * 关键词通道按「命中词数」排序，词表越长得票越容易虚高：问「补办学生证和一卡通
         * 分别要带什么材料」时把「一卡通」扩成「校园卡/饭卡」，会让只提到校园卡的
         * 电动车管理办法、医保办法凭 1 个词命中挤进候选池，把真正该答的学生手册挤掉。
         * 而「饭卡丢了去哪补」这类两三个词的短问句，恰恰是别名不匹配就完全召不回来的场景。
         */
        private int maxTerms = 3;
    }

    @Data
    public static class Memory {

        /**
         * 总开关。关闭后既不注入也不抽取，链路退化为此前的纯会话内记忆
         */
        private boolean enabled = true;

        /**
         * 每轮注入 prompt 的记忆条数
         */
        private int topN = 6;

        /**
         * 规则没命中时是否让模型兜底抽取。会多一次模型调用，异步执行不阻塞回答
         */
        private boolean llmExtract = true;
    }

    @Data
    public static class Hybrid {

        /**
         * 是否启用混合检索；关闭后退化为纯向量检索，便于 A/B 对比
         */
        private boolean enabled = true;

        /**
         * 每一路召回的条数
         */
        private int recallK = 20;

        /**
         * 关键词通道粗筛池大小，进入精算的候选块上限
         */
        private int keywordPool = 40;

        /**
         * 关键词通道的实现方式：
         * <ul>
         *   <li>{@code tsvector}：入库时用 jieba 切词写 content_tsv，查询走 GIN 索引，
         *       实测关键词段 360ms → 29ms（默认）</li>
         *   <li>{@code position}：逐块子串匹配，全表顺序扫，保留用于 A/B 对照</li>
         * </ul>
         * 用 tsvector 前必须确认索引已回填（{@code POST /api/knowledge/reindex-terms}）。
         * 字段默认值与 {@code application.yml} 保持一致；漏回填时关键词通道会返回空，
         * {@code HybridRetrievalServiceImpl#keywordRecall} 会打警告并退回 position，
         * 属于「能跑但会慢」的降级，不是静默失败。
         */
        private String keywordMode = "tsvector";

        /**
         * RRF 融合常数，取 60 是常用经验值，作用是压平头部名次的差距
         */
        private int rrfK = 60;

        private double weightVector = 1.0;

        private double weightKeyword = 1.0;

        private Title title = new Title();

        // 原 keywordBypassCoverage（0.85）已移除：它依赖的「向量分低于阈值」判据
        // 随 min-similarity 一起删掉了（向量分 0.55~0.78 与答案有无无关），
        // 全项目对它的 getter 零引用，属于跟着死配置一起埋葬的孤儿字段。

        private Rerank rerank = new Rerank();
    }

    /**
     * 标题信号。三处生效：召回（标题通道）、重排补位（不占 RRF 名额）、重排输入前缀 + 覆盖率加成。
     * <p>
     * 三个开关分开配，是为了在同一份金标上做消融：标题信号在「名录页」问题上收益极大
     * （《城市管理专业介绍》正文通篇不提「马克思主义学院」），但在通知类问题上会把
     * 标题同样含泛词的旧文档挤进候选池，需要按实测决定每一处留不留。
     */
    @Data
    public static class Title {

        /**
         * 标题通道总开关：关闭后退回「向量 + 关键词」两路
         */
        private boolean enabled = true;

        /**
         * 标题命中的文档在重排阶段额外占几个名额（在 RRF 选出的 {@code pool-size} 之外追加）。
         * <p>
         * 不设成 0 是因为标题命中的文档往往只有单路命中，按 RRF 一定排不进前 16，
         * 而它恰恰是名录类问题的唯一来源。12 是实测出来的：4 个名额时《教育科学学院_专业设置》
         * 压线进不来（Hit@3 86.7%）；8 个名额时升到 93.3%，但《城市管理专业介绍》这类
         * 文件名较长的页面仍排在第 10 位左右进不来；给到 12，名录金标 Hit@1 93.3%、Hit@3 100%，
         * 而 120 条通用金标一条没变（名录类问句本来就少），耗时只多 50ms。
         */
        private int quota = 12;

        /**
         * 标题通道只在「名录类问句」上开。
         * <p>
         * 这一路的价值只体现在「哪几个 / 简介 / 机构设置」这类问题上——答案的边界由标题划定，
         * 而正文常常不写自己的单位名。对「补考报名什么时候开始」这种答案藏在正文某一句的问题，
         * 标题通道完全是噪声：它按「查询词在标题里的覆盖率」捞人，「补考」两个字几乎每份通知标题都有，
         * 于是十几篇无关通知挤进候选池，把正文召回本已排第一的资料挤出重排名额
         * （120 条通用金标 Hit@1 48.3%→44.2%，且这还是在门槛 0.7、名额只给 4 个的前提下）。
         * <p>
         * 关掉这一行就退化成「所有问题都开标题通道」，作为对照实验用。
         */
        private boolean catalogOnly = true;

        /**
         * 召回条数上限
         */
        private int pool = 24;

        /**
         * 标题通道的命中门槛：查询词在标题里的覆盖率至少要有这么高。
         * <p>
         * 设成 0.7 是因为标题通道的伤害全来自「泛词碰巧命中」：
         * 「补考报名什么时候开始」里的「补考」几乎每份通知标题上都有，门槛一松，
         * 十几篇无关通知会挤进候选池，把正文召回本已排第一的资料挤出重排名单
         * （120 条通用金标 Hit@1 48.3%→41.7%，其中 12 条直接掉出前五）。
         * 而「XX 学院有哪些专业」这类问题，标题里必然同时有单位名与「专业」，
         * 覆盖率天然在 0.75 以上，门槛不影响它。
         */
        private double minCoverage = 0.7;

        /**
         * 每篇文档取几个分块。答案通常出现在开头（标题、导语、第一条），
         * 取太多会把长篇附件的几十个块灌进候选池
         */
        private int perDoc = 2;

        /**
         * 交叉编码重排的输入是否前置标题。
         * <p>
         * 交叉编码器只看得到正文，问「马院有哪些专业」时它无法判断《城市管理专业介绍》
         * 讲的就是马院——正文里一个字都没提。实测前置标题后，同一组候选里
         * 真答案从 0.41/0.13 升到 0.997/0.969，无关通知从 0.99 掉到 0.03。
         */
        private boolean rerankInput = true;

        /**
         * 只在「名录类问句」上给重排输入加标题。
         * <p>
         * 实测这是必须的：标题前缀在「XX 学院有哪些专业」这类问题上把 Hit@1 拉高 13 个点，
         * 但在「补考报名什么时候开始」这类**答案藏在正文某一句**的问题上反而把分数打乱
         * （120 条通用金标 Hit@1 48.3%→40.0%，其中 5 条直接从第 1 名掉出前五）。
         * 两类问题的差别在于：名录题的答案边界由标题划定，事实抽取题的答案在句子细节里，
         * 标题对后者只是噪音。
         */
        private boolean prefixCatalogOnly = true;

        /**
         * 标题词覆盖率对最终分的加成系数（乘性）：
         * {@code 最终分 = 基础分 × (1 + boost × 标题覆盖率)}。
         * <p>
         * 用乘性而不是加性：加性权重会破坏已经调好的 0.6/0.3/0.1 配比，
         * 乘性只表达「标题越对得上，这条越应该往前」，不改动原有比例。
         */
        private double boost = 0.5;
    }

    @Data
    public static class Rerank {
        /**
         * 重排时向量相似度的权重
         */
        private double weightVector = 0.6;
        /**
         * 重排时查询词覆盖率的权重
         */
        private double weightCoverage = 0.3;

        /**
         * 重排时相邻词共现（近似短语命中）的权重
         */
        private double weightPhrase = 0.1;

        /**
         * 是否启用 bge-reranker 神经重排。服务不可用时自动回退到上面的特征加权。
         */
        private boolean modelEnabled = true;

        /**
         * 重排服务地址
         */
        private String modelUrl = "http://127.0.0.1:8010/rerank";

        /**
         * 调用重排服务的超时时间，超时即降级，不拖慢问答
         */
        private int timeoutMs = 1500;

        /**
         * 送入神经重排的候选数，从融合结果里按 RRF 名次取
         */
        private int poolSize = 20;
    }

    /**
     * 文档摘要索引（Document Summary Index）。
     * <p>
     * 分块检索回答「哪段话有答案」，摘要索引回答「哪份资料讲这件事」。学生有一类问题
     * 问的正是后者（「学校对转专业有什么规定」「有没有实验室安全方面的文件」），
     * 而 400 字的分块里几乎没有「这是一份关于什么的规定」这种整体信息。
     * <p>
     * 用法是两级：先用摘要向量粗筛 N 篇文档，再回到每篇文档内部取与问题最相近的几块。
     * 这样召回的块可以来自全局向量排名很靠后的位置——只要它的文档整体上对题。
     */
    @Data
    public static class Summary {

        /**
         * 总开关。关闭后摘要层不参与召回，用于消融实验
         */
        private boolean enabled = true;

        /**
         * 文档级粗筛返回几篇文档。
         * <p>
         * 不能太大：每篇还要再取 {@code per-doc} 个块，8 篇 × 2 块 = 16 条候选，
         * 已经和向量通道（40 条）同一量级；给到 20 篇就会把候选池灌满无关块。
         */
        private int docK = 8;

        /**
         * 每篇文档取几个与问题最相近的块
         */
        private int perDoc = 2;

        /**
         * 摘要相似度门槛。低于它的文档直接丢弃。
         * <p>
         * bge-m3 对任何中文问句都能给出 0.4~0.6 的相似度，没有门槛的话这条通道
         * 等于给每个问题都塞 16 条"沾边"的块，把 RRF 搅浑。0.55 是实测的分离点：
         * 「转专业的规定」对《普通高等学校学生管理规定》摘要 0.71，
         * 对《关于调整作息时间的通知》摘要 0.42。
         */
        private double minScore = 0.55;

        /**
         * 摘要通道在 RRF 里的权重。
         * <p>
         * 0.8 比向量/关键词通道（1.0）低：摘要只证明「文档对题」，不证明「这一块对题」，
         * 同等权重会让文档级命中压过块级命中。
         * <p>
         * 也试过把它换成"重排补位"（见 {@link #quota}），两种方案的实测见 5.13 节：
         * 进 RRF 在 120 题通用金标上 +1 Hit@3、不伤任何指标；补位在 12 题文档级金标上
         * MRR +0.042，但通用金标 -2 Hit@3。通用集是主基准，所以默认走 RRF，补位配额留 0。
         */
        private double weight = 0.8;

        /**
         * 摘要通道命中的文档在重排名额之外额外占几个位置。
         * <p>
         * 默认 0（关闭）。开着时：12 题文档级金标 MRR 0.5556→0.5972（+0.042），
         * 但 120 题通用金标 Hit@3 81→80、MRR 0.5597→0.5514——通用题里"整体沾边"的文档
         * 被硬塞进重排名额，挤掉了本来排在第 16 位的正确资料。主基准优先，故关闭。
         */
        private int quota = 0;
    }

    /**
     * HyDE：先让模型写一段「假设存在的答案」，再用这段文字的向量去检索。
     * <p>
     * 学生的问法和文档的写法中间隔着一次语体转换（「饭卡消磁了咋整」vs「校园卡因磁场
     * 影响失效的处理流程」）。假设答案把问句提前"翻译"成文档那种陈述句，两者的向量就落到了
     * 同一个邻域。代价是每次多一次模型调用，所以默认只在首轮低置信（本来就要拒答）时才跑，
     * 正常提问零额外延迟。
     */
    @Data
    public static class Hyde {

        /**
         * 总开关
         */
        private boolean enabled = true;

        /**
         * 触发时机：
         * <ul>
         *   <li>{@code low-confidence}：只在首轮低置信时触发（默认）</li>
         *   <li>{@code always}：每个问题都跑，用于 A/B 测上限</li>
         * </ul>
         */
        private String mode = "low-confidence";

        /**
         * 假设答案的字数上限。太长会把无关内容带进向量，
         * 太短（<50 字）又和问句本身区分不开，起不到语体转换的作用
         */
        private int maxChars = 160;

        /**
         * 超时即放弃，沿用首轮结果。与查询改写共用一套思路：救助不能拖慢正常链路
         */
        private int timeoutMs = 6000;
    }

    /**
     * 对话模型的路由与兜底。
     * <p>
     * 整条链路里只有"生成"这一环在容器外（云端 API），其余（向量化、检索、重排）都在本地。
     * 云端出问题的表现不是变慢，而是**整站不可用**：配额打满返回 429，Spring AI 转成异常，
     * 用户拿到 400/500。实测过一次（火山方舟安全体验模式额度用尽），所以加了本地兜底：
     * 云端失败即切 Ollama，答案质量下降但系统不停。
     */
    @Data
    public static class Model {

        /**
         * 总开关。关掉后行为与以前完全一致（只调云端，失败即报错），便于做对比实验
         */
        private boolean fallbackEnabled = true;

        /**
         * 本地优先开关：为 true 时所有问答直接走本地 Ollama，<b>完全不尝试云端</b>。
         * <p>
         * 与 {@code fallback-enabled} 的区别：后者是"先试云端、失败才切本地"，
         * 每条问题仍要先付一次 429 的往返（约 0.5 秒，云端还连着的话更久）；
         * 本开关直接把云端从链路上摘掉，用于演示与离线答辩场景。
         * <p>
         * 切回云端优先：把它改回 false，同时 {@code CHAT_PROVIDER} 改回 openai。
         */
        private boolean localFirst = false;

        /**
         * 本地模型的思考档位：{@code off} / {@code low} / {@code medium} / {@code high}。
         * <p>
         * 直接发给 Ollama 请求体的 {@code think} 字段——它同时接受布尔值和档位字符串
         * （0.40 起支持档位，对应 Qwen3 系列自带的思考预算）。
         * <p>
         * <b>为什么用档位而不是开关</b>：同一道公寓计数题、同样的资料与上下文，实测差异巨大：
         * <table>
         *   <tr><th>档位</th><th>思考字数</th><th>总 token</th><th>耗时</th></tr>
         *   <tr><td>off</td><td>0</td><td>~120</td><td>~5s</td></tr>
         *   <tr><td>low</td><td>1413</td><td>536</td><td>13.8s</td></tr>
         *   <tr><td>medium</td><td>2189</td><td>800</td><td>19.9s</td></tr>
         *   <tr><td>high</td><td>3426</td><td>1427</td><td>35.4s</td></tr>
         * </table>
         * 而不带档位的 {@code think:true} 等于 high 且不封顶，曾出现思考 4722 字、
         * 端到端 97 秒的记录。9B 在 8 GB 卡上每秒约 26 token，思考长度直接决定可不可用，
         * 所以默认给 {@code low}：既有"逐条核对"的效果，又不至于让演示等一分半。
         * <p>
         * 想彻底关掉写 {@code off}；做对比实验时改这一行即可，不用改代码。
         */
        private String thinkLevel = "off";

        /**
         * 是否打开思考。{@code off} 以外的任何档位都算打开
         */
        public boolean isThink() {
            return thinkLevel != null && !"off".equalsIgnoreCase(thinkLevel.trim());
        }

        /**
         * 开思考时使用的上下文窗口。
         * <p>
         * 原理上这个值应明显大于 {@link #fallbackNumCtx}：ollama 的 {@code num_ctx} 是
         * 「提示词 + 思考 + 正文」的总预算，思考动辄吃 1000~2000 token。实测 4096 下，
         * RAG 的 prompt 加上思考就把预算占满，<b>正文一个 token 都生成不出来</b>，接口返回空
         * content，只剩半截推理草稿——曾出现过把「用户问的是……我需要查看资料」当答案吐给用户。
         * <p>
         * <b>当前权衡（2026-11-18）</b>：{@code fallbackNumCtx} 因语料扩容已从 4096 提到 8192，
         * 两者因此相等。开思考路径的实际 num_ctx = max(fallback, think) 仍是 8192，
         * <b>与改动前完全一致</b>，没有引入新风险。之所以不再往上加 think：8GB 卡上
         * qwen3.5(5.34GB) + bge-m3(0.69GB) 已用 7.3GB，空闲仅 650MB，4K→8K 多约 0.27GB 尚可，
         * 再往上（如 12288）会逼近显存上限。思考吃光正文的情况改由 {@link #thinkTimeoutMs}
         * 超时后自动关思考重答来兜底（见 LocalOllamaClient#call）。
         */
        private int thinkNumCtx = 8192;

        /**
         * 兜底的本地模型。用 7B 而不是更小的 1.5B，是因为这个场景要读资料、
         * 要按"必须引用资料"的格式作答，太小会答飞
         */
        private String fallbackModel = "qwen2.5:7b";

        /**
         * 本地 Ollama 地址。容器内要写 host.docker.internal 或服务名，
         * 而不是 localhost（那是容器自己）
         */
        private String fallbackBaseUrl = "http://localhost:11434";

        /**
         * 关思考 / 思考超时降级重答时的上下文窗口。
         * <p>
         * 语料扩容到 150+ 份后，RAG prompt 本身已达 7000+ token（实测 7086），
         * 4096 会被 Ollama 直接以 400 拒绝（exceeds the available context size），
         * 不是静默截断而是硬报错。8192 覆盖这个体量；qwen3.5 混合注意力
         * 4K→8K 只多约 0.27GB 显存，8GB 卡有余量。
         */
        private int fallbackNumCtx = 8192;

        /**
         * 连续失败几次后熔断。默认 2：429 是确定性错误，试三次纯属浪费用户时间；
         * 留 2 次是为了抗一次偶发抖动
         */
        private int failureThreshold = 2;

        /**
         * 熔断时长。期间不再尝试云端，直接本地。
         * 60 秒是折中：太短会反复踩 429 的延迟，太长则云端恢复了还一直用本地
         */
        private long cooldownMs = 60000;

        /**
         * 单次同步调用超时。云端除了"快速失败"还会"连接挂住"，
         * 后者不设超时就是无限等待（流式走不到这个参数）
         */
        private long callTimeoutMs = 120000;

        /**
         * 开思考时的硬超时，超过就放弃这一轮思考、关掉思考重答。
         * <p>
         * 为什么不能像最初那样简单放宽到 300 秒：9B 在「资料里没有确切答案」时会一直找，
         * 现场实测某道熄灯时间题思考了 <b>192 秒、19464 字</b>，把 8192 的 num_ctx 吃光后
         * 正文 0 字，最后只给用户一个报错页；而同一题关掉思考 <b>8.7 秒</b>就答对了。
         * 也就是说这类"想太久"的回答不仅是慢，而且比不想更差。
         * <p>
         * 150 秒是实测出来的分界：正常的难问题 42~96 秒能出结果（校区题 42.6s、
         * 校训题 95.5s），跑到 150 秒以上的基本都是在原地打转，早点掐掉重来更划算
         */
        private long thinkTimeoutMs = 150000;
    }
}
