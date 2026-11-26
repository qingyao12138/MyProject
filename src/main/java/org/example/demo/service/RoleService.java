package org.example.demo.service;

import org.example.demo.vo.RoleVO;

import java.util.List;

/**
 * 角色目录维护。
 * <p>
 * 角色从「6 个写死的名字」变成数据之后，需要能新增、改中文名、删除。
 * 三条保护规则：
 * <ol>
 *   <li>内置角色（builtin=1）不能删除——它们是代码里引用的语义角色（ADMIN/DEPT_ADMIN 等）；</li>
 *   <li>还有账号在用的角色不能删除，否则这些账号会变成没有角色的孤儿；</li>
 *   <li>角色名（name）一经创建不可修改：它是权限判定与审计日志里的稳定标识。</li>
 * </ol>
 */
public interface RoleService {

    List<RoleVO> listRoles();

    /**
     * 新建角色。
     *
     * @param copyFrom 可选：从某个已有角色复制权限，省去逐条勾选
     */
    void createRole(String name, String label, String description, String copyFrom);

    /** 改中文名/描述；name 不可改 */
    void updateRole(String name, String label, String description);

    void deleteRole(String name);
}
