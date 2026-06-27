package com.xync.pojo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class WaybillTrace {
    private Integer id;
    private Integer waybillId;
    private String traceInfo;
    private LocalDateTime createTime;
}