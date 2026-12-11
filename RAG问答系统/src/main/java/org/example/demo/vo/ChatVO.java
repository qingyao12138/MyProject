package org.example.demo.vo;

import lombok.Data;

import java.util.List;

@Data
public class ChatVO {

    /**
     * 本轮问答的记录ID
     */
    private Long id;

    /**
     * 会话标识，前端需保存并在后续追问时回传
     */
    private String sessionId;

    private String answer;

    private List<SourceVO> sources;

    /**
     * 是否因知识库无相关内容而拒答
     */
    private Boolean refused;

    /**
     * 检索耗时（毫秒），便于统计与论文取数
     */
    private Long retrieveCostMs;

    /**
     * 本次检索模式：hybrid（向量+关键词混合）/ vector（纯向量）
     */
    private String retrievalMode;

    /**
     * 意图类型：CHITCHAT / NAVIGATION / KNOWLEDGE
     */
    private String intent;

    /**
     * 命中的办事导航条目，仅 NAVIGATION 意图有值
     */
    private NavigationVO navigation;

    /**
     * 引用校验结果：答案中的数字能否在引用的原文里找到依据
     */
    private CitationReport citation;

    /**
     * 答案是否直接取自查询缓存。前端标注「缓存」，也便于统计命中率
     */
    private Boolean cached;

    /**
     * 拒答时的建议部门 id：从低置信候选分块所属文档的部门计数取最高者。
     * 前端「提交给部门解答」卡片把这个部门置顶并标「建议」；
     * 没有部门线索时为 null（下拉默认「交给学校统一处理」）。
     */
    private Long suggestedDepartmentId;

    private String suggestedDepartmentName;
}
