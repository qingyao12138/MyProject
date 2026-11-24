package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.CreateDepartmentAdminRequest;
import org.example.demo.dto.DepartmentRequest;
import org.example.demo.service.DepartmentService;
import org.example.demo.vo.DepartmentVO;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 部门管理接口。
 * <p>
 * 读接口对所有登录用户开放（学生提交待解答问题时要选部门）；
 * 写接口仅超级管理员（见 SecurityConfig）。
 */
@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {

    private final DepartmentService departmentService;

    @GetMapping
    public Result<List<DepartmentVO>> list() {
        return Result.success(departmentService.list());
    }

    @PostMapping
    @AuditLog(module = "部门管理", action = "创建部门")
    public Result<Void> create(@RequestBody DepartmentRequest request) {
        departmentService.create(request);
        return Result.success();
    }

    @PutMapping("/{id}")
    @AuditLog(module = "部门管理", action = "修改部门")
    public Result<Void> update(@PathVariable Long id, @RequestBody DepartmentRequest request) {
        departmentService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "部门管理", action = "删除部门")
    public Result<Void> delete(@PathVariable Long id) {
        departmentService.delete(id);
        return Result.success();
    }

    /**
     * 为部门创建管理员账号（一部门一个）。
     * 密码规则与注册一致，返回账号名便于界面回显。
     */
    @PostMapping("/{id}/admin")
    @AuditLog(module = "部门管理", action = "创建部门管理员")
    public Result<String> createAdmin(@PathVariable Long id,
                                      @RequestBody CreateDepartmentAdminRequest request) {
        return Result.success(departmentService.createAdmin(id, request));
    }
}
