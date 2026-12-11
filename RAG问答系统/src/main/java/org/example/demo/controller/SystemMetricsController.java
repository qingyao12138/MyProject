package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.service.SystemMetricsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 系统运行状态。仅管理员可访问（见 SecurityConfig）。
 * 依赖健康不在这里——前端同时调 /api/health，两者组合成完整的「系统状态」页。
 */
@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class SystemMetricsController {

    private final SystemMetricsService systemMetricsService;

    @GetMapping("/metrics")
    public Result<Map<String, Object>> metrics() {
        return Result.success(systemMetricsService.snapshot());
    }
}
