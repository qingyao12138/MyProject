package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.IntegrationRunRequest;
import org.example.demo.service.DbIntegrationService;
import org.example.demo.vo.IntegrationStatusVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 数据库接入（管理员）。
 *
 * <p>接口放在 {@code /api/admin/integration/**}，鉴权规则见 {@code ApiSecurityRules}：
 * 需要 {@code PERM:integration:manage}，默认只有 ADMIN 有。</p>
 */
@RestController
@RequestMapping("/api/admin/integration")
@RequiredArgsConstructor
public class DbIntegrationController {

    private final DbIntegrationService integrationService;

    /** 开关状态 + 本次进度 + 导出器连通性 */
    @GetMapping("/status")
    public Result<IntegrationStatusVO> status() {
        return Result.success(integrationService.status());
    }

    /** 管理员启用 / 停用 */
    @AuditLog(module = "SYSTEM", action = "数据库接入开关")
    @PutMapping("/enabled")
    public Result<IntegrationStatusVO> setEnabled(@RequestBody Map<String, Object> body,
                                                  Authentication authentication) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"))
                || "true".equalsIgnoreCase(String.valueOf(body.get("enabled")));
        return Result.success(integrationService.setEnabled(enabled, userId(authentication)));
    }

    /** 提交一次接入（异步） */
    @AuditLog(module = "SYSTEM", action = "开始数据库接入", recordArgs = false)
    @PostMapping("/run")
    public Result<IntegrationStatusVO> run(@RequestBody IntegrationRunRequest request,
                                           Authentication authentication) {
        try {
            return Result.success(integrationService.start(request, userId(authentication)));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    private long userId(Authentication authentication) {
        return Long.parseLong(String.valueOf(authentication.getPrincipal()));
    }
}
