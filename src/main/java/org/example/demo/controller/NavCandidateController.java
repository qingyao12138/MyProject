package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.entity.NavCandidate;
import org.example.demo.service.NavCandidateService;
import org.example.demo.util.AuthUtils;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 高频问答 → 导航卡片候选的审核接口（全部归 nav:manage）。
 */
@RestController
@RequestMapping("/api/nav-candidates")
@RequiredArgsConstructor
public class NavCandidateController {

    private final NavCandidateService navCandidateService;

    /** 扫描问答历史，把重复提问聚成候选卡片；已生成过的簇会跳过 */
    @PostMapping("/scan")
    public Result<Map<String, Object>> scan() {
        return Result.success(navCandidateService.scan());
    }

    @GetMapping("/list")
    public Result<List<NavCandidate>> list(@RequestParam(required = false) Integer status) {
        return Result.success(navCandidateService.list(status));
    }

    /** 待审核数量：导航页入口的角标 */
    @GetMapping("/count")
    public Result<Long> countPending() {
        return Result.success(navCandidateService.countPending());
    }

    /** 审核人先改草稿（标题/步骤/材料/部门/联系方式），再决定通过或驳回 */
    @PutMapping("/{id}")
    public Result<Void> updateDraft(@PathVariable Long id, @RequestBody NavCandidate draft) {
        navCandidateService.updateDraft(id, draft);
        return Result.success();
    }

    @PutMapping("/{id}/approve")
    public Result<Map<String, Object>> approve(@PathVariable Long id,
                                               @RequestBody(required = false) NavCandidate override,
                                               Authentication authentication) {
        return Result.success(navCandidateService.approve(id, override, AuthUtils.userId(authentication)));
    }

    @PutMapping("/{id}/reject")
    public Result<Void> reject(@PathVariable Long id, Authentication authentication) {
        navCandidateService.reject(id, AuthUtils.userId(authentication));
        return Result.success();
    }
}
