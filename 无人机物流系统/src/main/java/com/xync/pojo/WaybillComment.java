package com.xync.pojo;


import lombok.Data;
import java.time.LocalDateTime;

@Data
public class WaybillComment {
    private Integer id;
    private Integer waybillId;          // 运单 ID
    private Integer userId;             // 评价用户 ID
    private String username;            // 评价用户名
    private Integer rating;             // 评分 (1-5 星)
    private String content;             // 评价内容
    private LocalDateTime createTime;   // 评价时间
    private String replyContent;        // 回复内容
    private Integer replyUserId;        // 回复的用户 ID
    private String replyUsername;       // 回复的用户名
    private String goodsName; // 添加货物名称字段
    private LocalDateTime replyTime;    // 回复时间
}