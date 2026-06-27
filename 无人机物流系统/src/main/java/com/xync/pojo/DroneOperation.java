package com.xync.pojo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class DroneOperation {
    private Integer id;
    private Integer droneId;
    private Integer userId;
    private String operationType;
    private String operationName;
    private String operationResult;
    private String operationStatus;
    private String voiceCommand;
    private String aiResponse;
    private String imageUrl;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime executeTime;
}
