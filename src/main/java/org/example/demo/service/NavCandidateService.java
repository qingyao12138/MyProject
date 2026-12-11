package org.example.demo.service;

import org.example.demo.entity.NavCandidate;

import java.util.List;
import java.util.Map;

/**
 * 高频问答 → 办事导航卡片候选。
 * <p>
 * 三个动作：扫描（把重复提问聚成候选）、审核（通过则上架导航 / 驳回）、编辑草稿。
 */
public interface NavCandidateService {

    /**
     * 扫描问答历史，把同一问题（及相似问法）聚成候选卡片。
     * 已生成过的簇会跳过，不会重复刷候选。
     */
    Map<String, Object> scan();

    List<NavCandidate> list(Integer status);

    long countPending();

    /** 审核人可先改再通过，只允许改标题/步骤/材料/部门/联系方式 */
    void updateDraft(Long id, NavCandidate draft);

    /** 通过：写入 navigation 正式上架，候选标记为已通过 */
    Map<String, Object> approve(Long id, NavCandidate override, Long reviewerId);

    void reject(Long id, Long reviewerId);
}
