package org.example.demo.controller;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.entity.UserMemory;
import org.example.demo.service.UserMemoryService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 用户长期记忆接口。
 * <p>
 * 每个用户只能操作自己的记忆，userId 一律取自 token，不接收前端传参。
 */
@RestController
@RequestMapping("/api/memory")
@RequiredArgsConstructor
public class MemoryController {

    private final UserMemoryService userMemoryService;

    @GetMapping("/list")
    public Result<List<UserMemory>> list(Authentication authentication) {
        return Result.success(userMemoryService.list(userId(authentication)));
    }

    /**
     * 手动记一条，等价于在对话里说「记住……」
     */
    @PostMapping("/add")
    public Result<UserMemory> add(@RequestBody MemoryRequest request, Authentication authentication) {
        UserMemory memory = userMemoryService.add(userId(authentication),
                request.getKind(), request.getContent(), "手动添加");
        if (memory == null) {
            return Result.error(400, "记忆内容不能为空");
        }
        return Result.success(memory);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, Authentication authentication) {
        return userMemoryService.delete(userId(authentication), id)
                ? Result.success()
                : Result.error(404, "记忆不存在");
    }

    @DeleteMapping("/clear")
    public Result<Map<String, Integer>> clear(Authentication authentication) {
        return Result.success(Map.of("deleted", userMemoryService.clear(userId(authentication))));
    }

    private Long userId(Authentication authentication) {
        return (Long) authentication.getPrincipal();
    }

    @Data
    public static class MemoryRequest {

        private String kind;

        @NotBlank(message = "记忆内容不能为空")
        private String content;
    }
}
