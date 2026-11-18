package org.example.demo.vo;

import lombok.Data;

import java.util.List;

/**
 * 引用校验结果。
 * <p>
 * 校验的是"答案里的说法能不能在引用的原文里找到依据"，不是"答案对不对"。
 * 前者是幻觉检测，后者需要人工标注。
 */
@Data
public class CitationReport {

    /**
     * 是否全部通过：无悬空编号、无查不到出处的数字
     */
    private Boolean grounded;

    /**
     * 含事实信息的句子中，标注了引用且通过校验的比例
     */
    private Double coverage;

    /**
     * 标注了引用但资料里不存在该编号
     */
    private List<Integer> danglingRefs;

    /**
     * 未通过校验的片段，附原因
     */
    private List<String> unsupported;

    /**
     * 参与校验的事实性句子数
     */
    private Integer checkedSentences;
}
