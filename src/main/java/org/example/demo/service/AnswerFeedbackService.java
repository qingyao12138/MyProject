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
}
