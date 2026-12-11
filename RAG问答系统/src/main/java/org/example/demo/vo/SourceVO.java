package org.example.demo.vo;

import lombok.Data;

@Data
public class SourceVO {

    private Long documentId;

    private String documentName;

    /**
     * 命中的文本分块ID（document_chunks.id）
     */
    private Long chunkId;

    private Integer pageNum;

    /**
     * 向量余弦相似度（0~1）
     */
    private Double similarity;

    /**
     * 关键词覆盖率，0~1
     */
    private Double keywordScore;

    /**
     * 重排后的最终得分，0~1
     */
    private Double finalScore;

    /**
     * bge-reranker 交叉编码打分，0~1；未启用神经重排时为空
     */
    private Double rerankScore;

    /**
     * 资料发布年份，从标题或正文里解析；解析不出时为空
     */
    private Integer publishYear;

    /**
     * 命中的文本分块原文，供前端展开查看出处。
     * 开启窗口扩展时，这里已经拼上了命中块前后的相邻块
     */
    private String content;

    /**
     * 在 {@code content} 里命中文本（子块原句）的起始偏移量，从 0 开始；未知时为空。
     * <p>
     * 父块超过单条预算需要二次截断时，截断会以这个位置为中心取窗——命中句必须留在
     * 送进模型的正文里，否则扩展上下文等于白做。该字段随接口返回，前端也可用它
     * 高亮「这句话是从哪来的」。
     */
    private Integer hitOffset;

    /**
     * 是否做过相邻块扩展。前端可据此提示「已展示上下文」，也便于评测时区分
     */
    private Boolean expanded;

    /**
     * 上下文取自哪个父块（document_parents.id）。
     * <p>
     * 为空表示这条来源没有父块可扩，正文仍是命中子块本身——前端据此决定要不要
     * 显示「整章」字样，也方便排查「为什么这段没有上下文」。
     */
    private Long parentId;

    /**
     * 父块所属章节，如「第六章 待遇保障」；段落类文档为空。
     * <p>
     * 引用展示用：读者看《管理办法》第 3 条时，能立刻知道它出自哪一章。
     */
    private String chapter;

    /**
     * 在答案里第一次被引用的先后次序，从 1 开始；答案为 null 表示模型全程没引用过这段资料。
     * <p>
     * 检索得分排出来的顺序和读者真正读到的顺序常常不是一回事：综合分第一的可能是
     * 一份泛泛的通知，答案里真正被引用的却是第 4 条。按引用次序展示，读者往下看依据时
     * 不用来回跳。<b>注意</b>：这个字段只影响展示顺序，不能用来重排数组——
     * 数组下标就是答案里 [n] 的编号来源，重排会让所有引用错位。
     */
    private Integer citeOrder;

    /**
     * 命中文档的完整文本（按块顺序拼接，去掉每块的【文档 · 章节】前缀），供前端
     * 以「一篇完整资料」的形式展示出处；超长文档截断到 {@code FULL_TEXT_CAP}。
     * 为空表示历史记录等场景拿不到原文，前端退回展示 {@code content}。
     */
    private String fullText;

    /**
     * 官网原文链接。为空表示人工上传的附件或老数据没有回填，前端不渲染链接入口。
     */
    private String sourceUrl;

    /**
     * 命中切片在 {@code fullText} 中的起始偏移（含），从 0 开始
     */
    private Integer matchStart;

    /**
     * 命中切片在 {@code fullText} 中的结束偏移（不含）
     */
    private Integer matchEnd;
}
