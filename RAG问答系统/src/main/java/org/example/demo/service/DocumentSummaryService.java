package org.example.demo.service;

import java.util.Map;

/**
 * 文档级摘要索引的构建与维护。
 * <p>
 * 摘要索引是块检索之上的一层粗粒度召回：一篇文档一行摘要 + 一个向量。
 * 构建分两条路，可以混用：
 * <ul>
 *   <li>{@link #buildExtractive} —— 文件名 + 章节标题 + 首段拼装，不调模型，全库分钟级铺满；</li>
 *   <li>{@link #buildLlm} —— 让对话模型读节选后写自然语言摘要，语义密度更高，按批精化。</li>
 * </ul>
 * 两条路写同一张表，检索侧不区分来源，所以可以先铺满再逐步升级，不会出现覆盖空洞。
 */
public interface DocumentSummaryService {

    /**
     * 补齐抽取式摘要：只处理还没有摘要的文档，可反复调用（幂等）。
     *
     * @param limit 本次最多处理多少篇，分批跑便于观察进度
     * @return 处理篇数、失败数、耗时等统计
     */
    Map<String, Object> buildExtractive(int limit);

    /**
     * 用对话模型把摘要精化为自然语言版本。
     * <p>
     * 只处理 {@code origin != 'llm'} 的文档，也就是会覆盖抽取式版本、但不会重复调用模型，
     * 中断后重跑会从断点继续。
     *
     * @param limit       本次最多处理多少篇
     * @param concurrency 并发调用模型的线程数，云端接口一般 4~8 比较稳
     */
    Map<String, Object> buildLlm(int limit, int concurrency);

    /**
     * 为单篇文档生成抽取式摘要并写入。上传资料后调用，
     * 保证新入库的文件立刻具备文档级召回能力，不必等批量任务。
     */
    void summarizeOne(Long documentId);

    /**
     * 覆盖率统计：总文档数、已有摘要数、按来源细分、待处理数
     */
    Map<String, Object> stats();
}
