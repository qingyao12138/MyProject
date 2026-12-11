package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.dto.GraphQueryRequest;
import org.example.demo.service.KnowledgeGraphService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 校园知识图谱：重建、看板、调试查询。
 *
 * <p>图谱是问答链路的补充，不对外暴露给普通用户；这三个接口都归知识库相关权限。
 */
@RestController
@RequestMapping("/api/graph")
@RequiredArgsConstructor
public class GraphController {

    private final KnowledgeGraphService graphService;

    /** 全量重建：从部门、导航、文档归属、课表 CSV 重新灌入 */
    @PostMapping("/rebuild")
    public Result<Map<String, Object>> rebuild() {
        return Result.success(graphService.rebuild());
    }

    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(graphService.stats());
    }

    /** 调试：给一个问句，看它命中了哪些实体、带出了哪些关系 */
    @PostMapping("/query")
    public Result<Map<String, Object>> query(@RequestBody GraphQueryRequest request) {
        return Result.success(graphService.explain(request.getQuestion()));
    }
}
