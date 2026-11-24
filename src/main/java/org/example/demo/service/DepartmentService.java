package org.example.demo.service;

import org.example.demo.dto.CreateDepartmentAdminRequest;
import org.example.demo.dto.DepartmentRequest;
import org.example.demo.vo.DepartmentVO;

import java.util.List;

/**
 * 部门管理（超级管理员维护部门清单与部门管理员账号）。
 */
public interface DepartmentService {

    /** 部门列表（含文档数/待解答数/管理员账号名） */
    List<DepartmentVO> list();

    void create(DepartmentRequest request);

    void update(Long id, DepartmentRequest request);

    /** 软删除；部门下还有文档或待解答问题时拒绝 */
    void delete(Long id);

    /**
     * 为部门创建 DEPT_ADMIN 账号（一部门一个）。
     * 密码规则与注册一致（≥8 位且字母+数字），BCrypt 存储。
     *
     * @return 创建的账号名
     */
    String createAdmin(Long departmentId, CreateDepartmentAdminRequest request);

    /** 当前用户的部门 id（DEPT_ADMIN 专用；其他角色返回 null） */
    Long departmentOf(Long userId);
}
