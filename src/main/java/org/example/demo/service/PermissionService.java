package org.example.demo.service;

import org.example.demo.vo.PermissionVO;
import org.example.demo.vo.RolePermissionVO;
import org.example.demo.vo.UserPermissionVO;

import java.util.List;
import java.util.Set;

/**
 * 权限点服务：角色权限预设 / 账号级授予收回 / 鉴权链所需的有效权限计算。
 * <p>
 * 设计要点：权限的「真相」只在数据库（permissions / role_permissions /
 * user_permissions）里，代码不缓存也不写死任何角色的权限集——除了两处兜底：
 * ADMIN 恒有全部权限（防误配置锁死系统），以及预设常量（仅用于「恢复默认」）。
 */
public interface PermissionService {

    /** 全部权限点（按模块与顺序） */
    List<PermissionVO> listAll();

    /** 角色权限矩阵（6 行） */
    List<RolePermissionVO> listRoleMatrix();

    /** 整组替换某角色的权限；ADMIN 不可编辑 */
    void updateRolePermissions(String role, List<String> codes);

    /** 恢复该角色的默认预设；ADMIN 恢复为全量 */
    void resetRolePermissions(String role);

    /** 某账号的权限详情（角色继承 / 授予 / 收回 / 生效） */
    UserPermissionVO getUserPermissions(Long userId);

    /** 整组替换某账号的例外项；ADMIN 不可配置 */
    void updateUserPermissions(Long userId, List<String> granted, List<String> revoked);

    /**
     * 有效权限（鉴权链每次请求调用）。ADMIN 直接返回全量，不查映射表。
     */
    Set<String> effectivePermissions(Long userId, String role);

    /** 单点判断，Service 内部做细粒度控制时使用 */
    boolean hasPermission(Long userId, String role, String code);

    /** 全部权限码（ADMIN 兜底与参数校验用） */
    Set<String> allCodes();
}
