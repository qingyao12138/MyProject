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

    /** 本部门已绑定的账号（不限角色，含禁用账号） */
    List<org.example.demo.vo.DepartmentAccountVO> listAccounts(Long departmentId);

    /**
     * 可加入本部门的候选账号：未绑定部门、或当前属于其他部门（绑定即转移）。
     * 超级管理员不出现在候选里——超管是全局视角，不归属任何部门。
     */
    List<org.example.demo.vo.DepartmentAccountVO> listCandidates(Long departmentId, String keyword);

    /** 把已有账号绑定到本部门（若原属其他部门则为转移） */
    void bindAccount(Long departmentId, Long userId);

    /**
     * 把账号移出本部门（department_id 置空）。
     * 部门管理员不能直接移出：没有部门归属的 DEPT_ADMIN 会被文档权限判定拒绝，
     * 等于把人锁死。必须先在用户管理里改成其他角色。
     */
    void unbindAccount(Long departmentId, Long userId);
}
