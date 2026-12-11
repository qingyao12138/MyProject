package org.example.demo.service;

import org.example.demo.dto.AnswerFeedbackRequest;
import org.example.demo.vo.AnswerFeedbackStatsVO;

import java.util.List;
import java.util.Map;

public interface AnswerFeedbackService {

    /** 提交或覆盖一条评价（同一人对同一条回答只保留最后一次） */
    void submit(Long userId, AnswerFeedbackRequest request);

    /** 看板汇总 */
    AnswerFeedbackStatsVO stats();

    /** 知识库缺口清单（差评问题归并后按次数排序） */
    List<AnswerFeedbackStatsVO.GapStat> gaps();

    /** 最近评价明细，管理员排查用 */
    List<Map<String, Object>> recent(int rating, int limit);

    /**
     * 把一个知识缺口转成待解答单，进入 pending_questions 流转。
     *
     * <p>这是「踩 → 缺口 → 补录 → 重新可答」闭环的起点：管理员在看板上看到反复被踩的
     * 问题，一键转成待办；部门管理员回答后，回答会自动切块入库，下次同类问题就能命中。
     *
     * @param operatorId   操作的管理员
     * @param question     缺口问题原文（按去标点文本与已有待办去重）
     * @param departmentId 指定承接部门；null = 进公共池，任何有答疑权限的部门可认领
     * @return true=新建成功；false=同类问题已存在待办，未重复创建
     */
    boolean promoteGap(Long operatorId, String question, Long departmentId);
}
