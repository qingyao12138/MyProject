package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FeedbackVO {

    private Long id;
    private Long userId;
    private String username;
    private String question;
    private String type;
    private Integer status;
    private String statusText;
    private LocalDateTime createTime;

    public void setStatus(Integer status) {
        this.status = status;
        switch (status) {
            case 0 -> this.statusText = "待处理";
            case 1 -> this.statusText = "已处理";
            case 2 -> this.statusText = "已忽略";
            default -> this.statusText = "未知";
        }
    }
}