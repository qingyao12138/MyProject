package org.example.demo.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.CreateUserRequest;
import org.example.demo.dto.UpdateUserRoleRequest;
import org.example.demo.service.UserService;
import org.example.demo.util.AuthUtils;
import org.example.demo.vo.UserVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 用户管理（仅超级管理员，见 SecurityConfig：/api/admin/** → hasRole("ADMIN")）。
 * <p>
 * 各角色的账号在这里统一创建：学生可批量建、教师/审核员/观察员按需建、
 * 部门管理员也可以（部门管理页的"建管理员"是同一条逻辑的快捷入口）。
 * 禁用与重置密码解决"人走了账号还在""密码忘了"两类日常运维问题。
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserService userService;

    @GetMapping
    public Result<Page<UserVO>> list(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size,
                                     @RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) String role) {
        return Result.success(userService.listUsers(keyword, role, page, size));
    }

    @PostMapping
    @AuditLog(module = "用户管理", action = "创建账号")
    public Result<Void> create(@RequestBody CreateUserRequest request) {
        userService.createUser(request);
        return Result.success();
    }

    /** 启用/禁用：status=1 启用、0 禁用（不能禁自己、不能禁最后一个超管） */
    @PutMapping("/{id}/status")
    @AuditLog(module = "用户管理", action = "启用/禁用账号")
    public Result<Void> setStatus(@PathVariable Long id,
                                  @RequestParam Integer status,
                                  Authentication authentication) {
        userService.setStatus(id, status, AuthUtils.userId(authentication));
        return Result.success();
    }

    /** 改角色与部门：超管的角色不可改；改成部门管理员时必须选部门 */
    @PutMapping("/{id}/role")
    @AuditLog(module = "用户管理", action = "修改角色")
    public Result<Void> updateRole(@PathVariable Long id,
                                   @RequestBody UpdateUserRoleRequest request,
                                   Authentication authentication) {
        try {
            userService.updateUserRole(id, request.getRole(), request.getDepartmentId(),
                    AuthUtils.userId(authentication));
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    /** 重置密码：返回一次性临时密码，前端只展示一次 */
    @PutMapping("/{id}/reset-password")
    @AuditLog(module = "用户管理", action = "重置密码")
    public Result<Map<String, String>> resetPassword(@PathVariable Long id) {
        String temp = userService.resetPassword(id);
        return Result.success(Map.of(
                "password", temp,
                "message", "临时密码只显示这一次，请转交用户并建议登录后修改"));
    }
}
