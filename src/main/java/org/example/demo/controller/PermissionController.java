package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.RolePermissionRequest;
import org.example.demo.dto.UserPermissionRequest;
import org.example.demo.service.PermissionService;
import org.example.demo.vo.PermissionVO;
import org.example.demo.vo.RolePermissionVO;
import org.example.demo.vo.UserPermissionVO;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 权限配置（仅超级管理员，或被单独授予 permission:manage / permission:assign 的账号）。
 * <p>
 * 三类操作对应页面三个标签页，权限点也拆开：
 * ① 权限点目录（只读，任一权限即可读）
 * ② 角色权限矩阵（permission:manage）
 * ③ 账号级授予/收回（permission:assign）
 */
@RestController
@RequestMapping("/api/admin/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final PermissionService permissionService;

    /** 权限点目录：前端的权限清单与分组标题都从这里来 */
    @GetMapping
    public Result<List<PermissionVO>> list() {
        return Result.success(permissionService.listAll());
    }

    /** 角色权限矩阵 */
    @GetMapping("/roles")
    public Result<List<RolePermissionVO>> roleMatrix() {
        return Result.success(permissionService.listRoleMatrix());
    }

    @AuditLog(module = "PERMISSION", action = "修改角色权限")
    @PutMapping("/roles/{role}")
    public Result<Void> updateRole(@PathVariable String role,
                                   @RequestBody RolePermissionRequest request) {
        try {
            permissionService.updateRolePermissions(role, request.getPermissions());
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    @AuditLog(module = "PERMISSION", action = "恢复角色默认权限")
    @PostMapping("/roles/{role}/reset")
    public Result<Void> resetRole(@PathVariable String role) {
        try {
            permissionService.resetRolePermissions(role);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    /** 账号权限详情（角色继承 + 授予 + 收回 + 生效） */
    @GetMapping("/users/{userId}")
    public Result<UserPermissionVO> userPermissions(@PathVariable Long userId) {
        try {
            return Result.success(permissionService.getUserPermissions(userId));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    @AuditLog(module = "PERMISSION", action = "修改账号权限")
    @PutMapping("/users/{userId}")
    public Result<Void> updateUserPermissions(@PathVariable Long userId,
                                              @RequestBody UserPermissionRequest request) {
        try {
            permissionService.updateUserPermissions(
                    userId, request.getGranted(), request.getRevoked());
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }
}
