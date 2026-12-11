package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.RoleRequest;
import org.example.demo.service.RoleService;
import org.example.demo.vo.RoleVO;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色目录维护。
 * <p>
 * 读：有 role:manage / permission:manage / user:view 都能看（用户管理页要拿角色下拉）；
 * 写：只有 role:manage——角色决定一整批人的能力，所以和「改某个角色的权限矩阵」分开授权。
 */
@RestController
@RequestMapping("/api/admin/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping
    public Result<List<RoleVO>> list() {
        return Result.success(roleService.listRoles());
    }

    @AuditLog(module = "PERMISSION", action = "新增角色")
    @PostMapping
    public Result<Void> create(@RequestBody RoleRequest request) {
        try {
            roleService.createRole(request.getName(), request.getLabel(),
                    request.getDescription(), request.getCopyFrom());
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    @AuditLog(module = "PERMISSION", action = "修改角色")
    @PutMapping("/{name}")
    public Result<Void> update(@PathVariable String name, @RequestBody RoleRequest request) {
        try {
            roleService.updateRole(name, request.getLabel(), request.getDescription());
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    @AuditLog(module = "PERMISSION", action = "删除角色")
    @DeleteMapping("/{name}")
    public Result<Void> delete(@PathVariable String name) {
        try {
            roleService.deleteRole(name);
            return Result.success();
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }
}
