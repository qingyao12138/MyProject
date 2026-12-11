package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.dto.RolePermissionRow;
import org.example.demo.entity.Department;
import org.example.demo.entity.Permission;
import org.example.demo.entity.RolePermission;
import org.example.demo.entity.User;
import org.example.demo.entity.UserPermission;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.PermissionMapper;
import org.example.demo.mapper.RoleMapper;
import org.example.demo.mapper.RolePermissionMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.mapper.UserPermissionMapper;
import org.example.demo.service.PermissionService;
import org.example.demo.util.AuditDetailContext;
import org.example.demo.vo.PermissionVO;
import org.example.demo.vo.RolePermissionVO;
import org.example.demo.vo.UserPermissionVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements PermissionService {

    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final UserPermissionMapper userPermissionMapper;
    private final RoleMapper roleMapper;
    private final UserMapper userMapper;
    private final DepartmentMapper departmentMapper;

    private static final String ADMIN = "ADMIN";

    /** 模块中文名。新增权限点时在这里补一行，前端分组标题自动跟着变 */
    private static final Map<String, String> MODULE_NAMES = new LinkedHashMap<>();

    static {
        MODULE_NAMES.put("chat", "问答与个人功能");
        MODULE_NAMES.put("knowledge", "知识库");
        MODULE_NAMES.put("pending", "部门答疑");
        MODULE_NAMES.put("ops", "运营数据（只读为主）");
        MODULE_NAMES.put("admin", "系统管理");
    }

    /**
     * 角色默认权限预设——只用于「恢复默认」，不参与鉴权判定。
     * 必须与 database/migrate-v16-permissions.sql 里的种子保持一致；
     * 不一致的后果不是安全问题，而是「恢复默认」恢复出一个没人预期的状态。
     */
    private static final Map<String, Set<String>> PRESET = new LinkedHashMap<>();

    static {
        Set<String> base = Set.of(
                "chat:ask", "chat:history", "memory:view", "feedback:submit",
                "nav:view", "pending:submit");
        PRESET.put("STUDENT", base);
        PRESET.put("TEACHER", union(base, "knowledge:view", "knowledge:upload"));
        PRESET.put("REVIEWER", union(base, "knowledge:view", "knowledge:upload", "knowledge:review"));
        PRESET.put("DEPT_ADMIN", union(base,
                "knowledge:view", "knowledge:upload", "knowledge:review", "knowledge:delete",
                "pending:answer"));
        PRESET.put("AUDITOR", union(base,
                "stats:view", "feedback:view", "log:view", "system:view"));
        // v24 管理员分工：学校管理员管内容与业务，系统管理员管账号与系统运行。
        // 两者权限互补、互不越界；ADMIN 仍是全量兜底，不参与日常分工。
        PRESET.put("SCHOOL_ADMIN", union(base,
                "knowledge:view", "knowledge:upload", "knowledge:review", "knowledge:delete",
                "knowledge:reindex", "knowledge:summary", "knowledge:cache",
                "pending:answer", "stats:view", "feedback:view", "feedback:handle",
                "nav:manage", "dept:view", "dept:member", "user:view"));
        PRESET.put("SYSTEM_ADMIN", union(base,
                "knowledge:view", "knowledge:trace",
                "log:view", "system:view", "integration:manage",
                "user:view", "user:manage", "user:reset-password",
                "role:manage", "permission:manage", "permission:assign",
                "dept:manage"));
        // ADMIN 由 allCodes() 动态给出全量，不走这个集合
    }

    private static Set<String> union(Set<String> base, String... extra) {
        Set<String> result = new LinkedHashSet<>(base);
        result.addAll(Arrays.asList(extra));
        return Collections.unmodifiableSet(result);
    }

    @Override
    public List<PermissionVO> listAll() {
        List<PermissionVO> result = new ArrayList<>();
        for (Permission p : permissionMapper.selectAllOrdered()) {
            PermissionVO vo = new PermissionVO();
            vo.setCode(p.getCode());
            vo.setName(p.getName());
            vo.setModule(p.getModule());
            vo.setModuleName(MODULE_NAMES.getOrDefault(p.getModule(), p.getModule()));
            vo.setDescription(p.getDescription());
            vo.setSort(p.getSort());
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<RolePermissionVO> listRoleMatrix() {
        List<RolePermissionVO> result = new ArrayList<>();
        for (RolePermissionRow row : rolePermissionMapper.selectMatrix()) {
            RolePermissionVO vo = new RolePermissionVO();
            vo.setRole(row.getRole());
            vo.setRoleLabel(labelOf(row.getRole()));
            vo.setPermissions(splitCodes(row.getCodes()));
            vo.setEditable(!ADMIN.equals(row.getRole()));
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional
    public void updateRolePermissions(String role, List<String> codes) {
        if (ADMIN.equals(role)) {
            throw new IllegalArgumentException("超级管理员恒有全部权限，不可编辑");
        }
        Long roleId = requireRole(role);
        Set<String> target = validateCodes(codes);
        Set<String> before = new TreeSet<>(rolePermissionMapper.selectCodesByRole(role));

        // 整组替换：先删后插。增量更新会留下「页面取消勾选但库里还在」的幽灵授权，
        // 而权限配置页的正确性完全依赖「页面所见 = 库里所存」
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId));
        insertRolePermissions(roleId, target);

        // 审计记差异而不是"提交了一份矩阵"：答辩被问"谁把审核员的删除权开了"，
        // 详情里要能直接看到 +knowledge:delete
        AuditDetailContext.set(diffText("角色 " + role, before, target));
        log.info("角色权限已更新：role={}，共 {} 项：{}", role, target.size(), target);
    }

    @Override
    @Transactional
    public void resetRolePermissions(String role) {
        Long roleId = requireRole(role);
        Set<String> target;
        if (ADMIN.equals(role)) {
            target = allCodes();
        } else {
            target = PRESET.get(role);
            if (target == null) {
                throw new IllegalArgumentException("该角色没有默认预设：" + role);
            }
        }
        Set<String> before = new TreeSet<>(rolePermissionMapper.selectCodesByRole(role));
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId));
        insertRolePermissions(roleId, target);
        AuditDetailContext.set(diffText("角色 " + role + " 恢复默认", before, target));
        log.info("角色权限已恢复默认：role={}，共 {} 项", role, target.size());
    }

    @Override
    public UserPermissionVO getUserPermissions(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        List<String> roles = userMapper.selectRoleNamesByUserId(userId);
        String role = roles.isEmpty() ? "STUDENT" : roles.get(0);
        boolean isAdmin = roles.contains(ADMIN);

        UserPermissionVO vo = new UserPermissionVO();
        vo.setUserId(userId);
        vo.setUsername(user.getUsername());
        vo.setRole(role);
        vo.setRoleLabel(labelOf(role));
        if (user.getDepartmentId() != null) {
            Department dept = departmentMapper.selectById(user.getDepartmentId());
            vo.setDepartmentName(dept == null ? null : dept.getName());
        }
        vo.setEditable(!isAdmin);

        List<String> roleCodes = rolePermissionMapper.selectCodesByRole(role);
        vo.setRolePermissions(roleCodes);
        vo.setGranted(permissionMapper.selectGrantedCodes(userId));
        vo.setRevoked(permissionMapper.selectRevokedCodes(userId));
        vo.setEffective(isAdmin
                ? new ArrayList<>(allCodes())
                : orderCodes(permissionMapper.selectEffectiveCodes(userId)));
        return vo;
    }

    @Override
    @Transactional
    public void updateUserPermissions(Long userId, List<String> granted, List<String> revoked) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        List<String> roles = userMapper.selectRoleNamesByUserId(userId);
        if (roles.contains(ADMIN)) {
            throw new IllegalArgumentException("超级管理员恒有全部权限，不可配置例外");
        }
        String role = roles.isEmpty() ? "STUDENT" : roles.get(0);
        // 账号级授权是"角色继承 ± 例外"，直接比对最终生效集合，
        // 比罗列"新增授予/取消授予/新增收回"更贴近阅读者关心的问题
        Set<String> before = new TreeSet<>(effectivePermissions(userId, role));
        Set<String> grantSet = validateCodes(granted);
        Set<String> revokeSet = validateCodes(revoked);
        Set<String> overlap = new TreeSet<>(grantSet);
        overlap.retainAll(revokeSet);
        if (!overlap.isEmpty()) {
            throw new IllegalArgumentException("同一权限不能既授予又收回：" + String.join("、", overlap));
        }

        userPermissionMapper.deleteByUserId(userId);
        insertUserPermissions(userId, grantSet, 1);
        insertUserPermissions(userId, revokeSet, 0);

        Set<String> after = new TreeSet<>(effectivePermissions(userId, role));
        AuditDetailContext.set(diffText(
                "账号 " + user.getUsername() + "（" + labelOf(role) + "）", before, after));
        log.info("账号权限已更新：userId={}（{}），授予 {} 项、收回 {} 项：授予={}，收回={}",
                userId, user.getUsername(), grantSet.size(), revokeSet.size(), grantSet, revokeSet);
    }

    @Override
    public Set<String> effectivePermissions(Long userId, String role) {
        if (ADMIN.equals(role)) {
            return allCodes();
        }
        return new LinkedHashSet<>(permissionMapper.selectEffectiveCodes(userId));
    }

    @Override
    public boolean hasPermission(Long userId, String role, String code) {
        return effectivePermissions(userId, role).contains(code);
    }

    @Override
    public Set<String> allCodes() {
        Set<String> codes = new LinkedHashSet<>();
        for (Permission p : permissionMapper.selectAllOrdered()) {
            codes.add(p.getCode());
        }
        return codes;
    }

    /* ---------------- 内部工具 ---------------- */

    private Long requireRole(String role) {
        if (role == null || role.isBlank()) {
            throw new IllegalArgumentException("角色不能为空");
        }
        Long roleId = roleMapper.selectIdByName(role);
        if (roleId == null) {
            throw new IllegalArgumentException("角色不存在：" + role);
        }
        return roleId;
    }

    private Set<String> validateCodes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<String> known = allCodes();
        Set<String> target = new LinkedHashSet<>(codes);
        List<String> unknown = target.stream().filter(c -> !known.contains(c)).toList();
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("未知权限码：" + String.join("、", unknown));
        }
        return target;
    }

    /** 按权限目录顺序输出，前端展示稳定（角色的权限顺序不应随数据库返回顺序抖动） */
    private List<String> orderCodes(List<String> codes) {
        Set<String> set = new LinkedHashSet<>(codes);
        return permissionMapper.selectAllOrdered().stream()
                .map(Permission::getCode)
                .filter(set::contains)
                .collect(Collectors.toList());
    }

    private void insertRolePermissions(Long roleId, Set<String> codes) {
        if (codes.isEmpty()) {
            return;
        }
        Map<String, Long> idByCode = permissionMapper.selectAllOrdered().stream()
                .collect(Collectors.toMap(Permission::getCode, Permission::getId));
        for (String code : codes) {
            RolePermission rp = new RolePermission();
            rp.setRoleId(roleId);
            rp.setPermissionId(idByCode.get(code));
            rolePermissionMapper.insert(rp);
        }
    }

    private void insertUserPermissions(Long userId, Set<String> codes, int granted) {
        if (codes.isEmpty()) {
            return;
        }
        Map<String, Long> idByCode = permissionMapper.selectAllOrdered().stream()
                .collect(Collectors.toMap(Permission::getCode, Permission::getId));
        for (String code : codes) {
            UserPermission up = new UserPermission();
            up.setUserId(userId);
            up.setPermissionId(idByCode.get(code));
            up.setGranted(granted);
            userPermissionMapper.insert(up);
        }
    }

    /** 角色中文名：以 roles.label 为准，自定义角色也能显示；查不到时退回角色名 */
    private String labelOf(String role) {
        String label = roleMapper.selectLabelByName(role);
        return label == null || label.isBlank() ? role : label;
    }

    /**
     * 生成「+新增 -移除」的可读差异。两边集合都按字典序，同样的改动每次写法一致，
     * 便于日志检索比对；没有变化时明确写「无变化」，避免详情为空看起来像没记上。
     */
    private String diffText(String prefix, Set<String> before, Set<String> after) {
        Set<String> added = new TreeSet<>(after);
        added.removeAll(before);
        Set<String> removed = new TreeSet<>(before);
        removed.removeAll(after);
        if (added.isEmpty() && removed.isEmpty()) {
            return prefix + "：无变化";
        }
        StringBuilder text = new StringBuilder(prefix).append("：");
        if (!added.isEmpty()) {
            text.append("+").append(String.join(" +", added));
        }
        if (!removed.isEmpty()) {
            if (!added.isEmpty()) {
                text.append(" ");
            }
            text.append("-").append(String.join(" -", removed));
        }
        return text.toString();
    }

    private List<String> splitCodes(String csv) {
        if (csv == null || csv.isBlank()) {
            return new ArrayList<>();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }
}
