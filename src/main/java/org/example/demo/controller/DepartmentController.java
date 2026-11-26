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

    /** 本部门已绑定的账号（部门页「账号」弹窗） */
    @GetMapping("/{id}/accounts")
    public Result<List<org.example.demo.vo.DepartmentAccountVO>> accounts(@PathVariable Long id) {
        return Result.success(departmentService.listAccounts(id));
    }

    /** 可绑定到本部门的候选账号，keyword 按账号名模糊搜 */
    @GetMapping("/{id}/accounts/candidates")
    public Result<List<org.example.demo.vo.DepartmentAccountVO>> candidates(
            @PathVariable Long id,
            @RequestParam(required = false) String keyword) {
        return Result.success(departmentService.listCandidates(id, keyword));
    }

    /** 把已有账号加入本部门（原属其他部门时为转移） */
    @PutMapping("/{id}/accounts/{userId}")
    @AuditLog(module = "部门管理", action = "绑定部门账号")
    public Result<Void> bindAccount(@PathVariable Long id, @PathVariable Long userId) {
        departmentService.bindAccount(id, userId);
        return Result.success();
    }

    /** 把账号移出本部门（部门管理员需先改角色） */
    @DeleteMapping("/{id}/accounts/{userId}")
    @AuditLog(module = "部门管理", action = "移出部门账号")
    public Result<Void> unbindAccount(@PathVariable Long id, @PathVariable Long userId) {
        departmentService.unbindAccount(id, userId);
        return Result.success();
    }
}
