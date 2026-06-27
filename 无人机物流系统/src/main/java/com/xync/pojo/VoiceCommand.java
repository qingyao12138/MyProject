package com.xync.pojo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class VoiceCommand {
    private Integer id;
    private Integer userId;
    private String commandText;        // 语音转换后的文字指令
    private String originalAudioUrl;   // 原始音频 URL
    private String executeStatus;      // 执行状态：0-待执行/1-执行中/2-已完成/3-执行失败
    private String executeResult;      // 执行结果描述
    private LocalDateTime createTime;  // 创建时间
    private LocalDateTime executeTime; // 执行时间
}