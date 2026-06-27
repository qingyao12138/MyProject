package com.xync.pojo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class AIGCConversation {
    private Integer id;
    private Integer userId;
    private String question;
    private String answer;
    private String conversationType; // CUSTOMER_SERVICE, ANALYSIS, RECOMMENDATION
    private Double sentimentScore;   // 情感得分
    private Integer waybillId;       // 关联运单 ID
    private LocalDateTime createTime;
}