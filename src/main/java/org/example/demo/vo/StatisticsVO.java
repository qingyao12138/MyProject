package org.example.demo.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class StatisticsVO {

    private Long totalQuestions;
    private Long totalDocuments;
    private Long totalUsers;
    private List<HotQuestionVO> hotQuestions;

    /** 会话数（distinct session_id）。比「问题数」更接近「来了多少人聊过」 */
    private Long totalSessions;

    /** 可检索分块总数。问答检索的实际单位是块，不是文档 */
    private Long totalChunks;

    /** 待审文档数。运营上最该被盯住的数字 */
    private Long pendingDocuments;

    /** 已下架文档数（含过期清理） */
    private Long offlineDocuments;

    /**
     * 答案评价：good / bad / total / goodRate（百分比，一位小数）。
     * rating = 1 好评，-1 差评。
     */
    private Map<String, Object> feedback;

    /** 近 14 天提问趋势：[{date: "11-05", count: 12}]，无提问的日期补 0 */
    private List<Map<String, Object>> trend;

    /** 知识库来源分布：[{source: "图书馆官网", count: 165}]，按文档数降序 */
    private List<Map<String, Object>> sources;
}
