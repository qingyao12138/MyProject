package com.xync.service;

import com.xync.pojo.AIGCConversation;

import java.math.BigDecimal;
import java.util.List;

public interface AIGCService {
    
    /**
     * 智能客服问答
     */
    String chatWithAI(String question, Integer userId, Integer waybillId);
    
    /**
     * 根据运单号查询运单
     */
    java.util.List<com.xync.pojo.Waybill> searchWaybillByCode(String waybillCode, Integer userId);
    
    /**
     * 情感分析
     */
    Double analyzeSentiment(String text);
    
    /**
     * 智能推荐无人机类型
     */
    String recommendDroneType(BigDecimal weight, String startAddress, String endAddress);
    
    /**
     * 生成运单报告
     */
    String generateReport(Integer userId, String reportType, String dateRange);
    
    /**
     * 获取用户对话历史
     */
    List<AIGCConversation> getUserConversations(Integer userId, Integer limit);
    
    /**
     * 保存对话记录
     */
    void saveConversation(AIGCConversation conversation);
}
