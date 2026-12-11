package org.example.demo.dto;

import lombok.Data;

import java.util.List;

/**
 * 批量删除文档请求：管理端多选后一次提交要删的文档 id。
 */
@Data
public class DeleteDocumentsRequest {

    private List<Long> ids;
}
