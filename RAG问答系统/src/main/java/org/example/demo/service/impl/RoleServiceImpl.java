package org.example.demo.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.entity.Role;
import org.example.demo.entity.RolePermission;
import org.example.demo.mapper.PermissionMapper;
import org.example.demo.mapper.RoleMapper;
import org.example.demo.mapper.RolePermissionMapper;
import org.example.demo.service.RoleService;
import org.example.demo.vo.RoleVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    /** 角色名规则：大写字母开头，只能含大写字母/数字/下划线，2~20 位 */
    private static final Pattern NAME_RULE = Pattern.compile("^[A-Z][A-Z0-9_]{1,19}$");

    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final PermissionMapper permissionMapper;

    @Override
    public List<RoleVO> listRoles() {
        return roleMapper.selectRoleCatalog();
    }

    @Override
    @Transactional
    public void createRole(String name, String label, String description, String copyFrom) {
        String roleName = name == null ? "" : name.trim().toUpperCase();
        if (!NAME_RULE.matcher(roleName).matches()) {
            throw new IllegalArgumentException(
                    "角色名只能是大写字母、数字与下划线，字母开头，2~20 位（例如 LAB_ADMIN）");
        }
        String roleLabel = requireLabel(label);
        if (roleMapper.selectIdByName(roleName) != null) {
            throw new IllegalArgumentException("角色已存在：" + roleName);
        }

        Role role = new Role();
        role.setName(roleName);
        role.setLabel(roleLabel);
        role.setBuiltin(0);
        role.setDescription(description == null ? null : description.trim());
        roleMapper.insert(role);

        // 从已有角色复制权限：新建角色通常与某个角色相近，逐条勾 20 项很烦
        if (copyFrom != null && !copyFrom.isBlank()) {
            Long sourceId = roleMapper.selectIdByName(copyFrom.trim().toUpperCase());
            if (sourceId == null) {
                throw new IllegalArgumentException("复制来源角色不存在：" + copyFrom);
            }
            List<String> codes = rolePermissionMapper.selectCodesByRole(copyFrom.trim().toUpperCase());
            if (!codes.isEmpty()) {
                var idByCode = permissionMapper.selectAllOrdered().stream()
                        .collect(java.util.stream.Collectors.toMap(
                                org.example.demo.entity.Permission::getCode,
                                org.example.demo.entity.Permission::getId));
                for (String code : codes) {
                    RolePermission rp = new RolePermission();
                    rp.setRoleId(role.getId());
                    rp.setPermissionId(idByCode.get(code));
                    rolePermissionMapper.insert(rp);
                }
            }
            log.info("角色已创建：{}（{}），从 {} 复制了 {} 项权限",
                    roleName, roleLabel, copyFrom, codes.size());
        } else {
            log.info("角色已创建：{}（{}），未分配权限", roleName, roleLabel);
        }
    }

    @Override
    public void updateRole(String name, String label, String description) {
        Role role = requireRole(name);
        String roleLabel = requireLabel(label);
        role.setLabel(roleLabel);
        role.setDescription(description == null ? null : description.trim());
        roleMapper.updateById(role);
        log.info("角色信息已更新：{} → {}", role.getName(), roleLabel);
    }

    @Override
    @Transactional
    public void deleteRole(String name) {
        Role role = requireRole(name);
        if (role.getBuiltin() != null && role.getBuiltin() == 1) {
            throw new IllegalArgumentException("内置角色不可删除：" + role.getLabel() + "（" + role.getName() + "）");
        }
        int userCount = roleMapper.selectRoleCatalog().stream()
                .filter(r -> r.getName().equals(role.getName()))
                .map(RoleVO::getUserCount)
                .findFirst()
                .orElse(0);
        if (userCount > 0) {
            throw new IllegalArgumentException(
                    "还有 " + userCount + " 个账号属于该角色，请先把他们改到其他角色再删除");
        }
        // role_permissions 有 ON DELETE CASCADE，权限映射会一起清掉
        roleMapper.deleteById(role.getId());
        log.info("角色已删除：{}（{}）", role.getName(), role.getLabel());
    }

    private Role requireRole(String name) {
        String roleName = name == null ? "" : name.trim().toUpperCase();
        Long id = roleMapper.selectIdByName(roleName);
        if (id == null) {
            throw new IllegalArgumentException("角色不存在：" + roleName);
        }
        return roleMapper.selectById(id);
    }

    private String requireLabel(String label) {
        String value = label == null ? "" : label.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("中文名不能为空");
        }
        if (value.length() > 30) {
            throw new IllegalArgumentException("中文名过长（≤30 字）");
        }
        return value;
    }
}
