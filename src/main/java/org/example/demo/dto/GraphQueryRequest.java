package org.example.demo.dto;

import lombok.Data;

/**
 * 图谱调试查询请求：给一个问句，返回命中的实体、关系与拼装后的上下文。
 */
@Data
public class GraphQueryRequest {

    private String question;
}
