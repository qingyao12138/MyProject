package org.example.demo;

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
import org.example.demo.service.impl.PermissionServiceImpl;
import org.example.demo.util.AuditDetailContext;
import org.example.demo.vo.UserPermissionVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 权限服务的白盒测试。
 * <p>
 * 这一层原来没有任何用例，靠 HTTP 手测——一旦改「有效权限」的合并方式或角色矩阵的写入方式，
 * 只能靠人点一遍。这里把三条最容易出事的规则钉住：
 * <p>
 * 1. **超管不可配置**：既不能改角色矩阵，也不能被单独授予/收回（防止把自己锁死）；
 * 2. **整组替换**：改角色/账号权限都是「先清空再写入」，不是增量，避免幽灵授权；
 * 3. **授予与收回互斥**：同一权限既授予又收回是配置错误，必须报错而不是后写覆盖前写。
 * <p>
 * 数据库用 Mockito 隔离，跑测试不需要起 PostgreSQL。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("权限服务：矩阵读写、账号授权、有效权限")
class PermissionServiceImplTest {

    @Mock
    private PermissionMapper permissionMapper;
    @Mock
    private RolePermissionMapper rolePermissionMapper;
    @Mock
    private UserPermissionMapper userPermissionMapper;
    @Mock
    private RoleMapper roleMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private DepartmentMapper departmentMapper;

    private PermissionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PermissionServiceImpl(
                permissionMapper, rolePermissionMapper, userPermissionMapper,
                roleMapper, userMapper, departmentMapper);
    }

    /* ---------------- 工具 ---------------- */

    private static Permission perm(long id, String code) {
        Permission p = new Permission();
        p.setId(id);
        p.setCode(code);
        p.setName(code);
        p.setModule(code.contains(":") ? code.substring(0, code.indexOf(':')) : "chat");
        p.setSort((int) id);
        return p;
    }

    /** 权限目录：服务里「码 → 主键」的映射与未知码校验都读它 */
    private void catalog(String... codes) {
        List<Permission> list = new ArrayList<>();
        for (int i = 0; i < codes.length; i++) {
            list.add(perm(i + 1, codes[i]));
        }
        when(permissionMapper.selectAllOrdered()).thenReturn(list);
    }

    private static User user(long id, String username) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        return u;
    }

    @AfterEach
    void clearAuditDetail() {
        // ThreadLocal 不随测试方法自动清，避免上一个用例的 diff 影响下一个断言
        AuditDetailContext.clear();
    }

    @Nested
    @DisplayName("角色权限")
    class RolePermissions {

        @Test
        @DisplayName("超管角色不可编辑：直接拒绝，且不碰数据库")
        void rejectsAdminRole() {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateRolePermissions("ADMIN", List.of("chat:ask")));
            assertTrue(e.getMessage().contains("超级管理员"));
            verify(rolePermissionMapper, never()).delete(any());
            verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
        }

        @Test
        @DisplayName("角色不存在时报错，而不是静默写入孤儿记录")
        void rejectsUnknownRole() {
            when(roleMapper.selectIdByName("GHOST")).thenReturn(null);
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateRolePermissions("GHOST", List.of("chat:ask")));
            assertTrue(e.getMessage().contains("角色不存在"));
        }

        @Test
        @DisplayName("未知权限码被拒绝：拼错的码不能悄悄进库")
        void rejectsUnknownCodes() {
            when(roleMapper.selectIdByName("STUDENT")).thenReturn(1L);
            catalog("chat:ask", "nav:view");
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateRolePermissions("STUDENT", List.of("chat:ask", "chat:assk")));
            assertTrue(e.getMessage().contains("chat:assk"));
            verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
        }

        @Test
        @DisplayName("整组替换：先清空再写入，写入条数等于提交的权限数")
        void replacesWholeSet() {
            when(roleMapper.selectIdByName("STUDENT")).thenReturn(7L);
            catalog("chat:ask", "nav:view", "pending:submit");

            service.updateRolePermissions("STUDENT", List.of("chat:ask", "nav:view"));

            // 先删后插：增量更新会留下「页面取消勾选但库里还在」的幽灵授权
            verify(rolePermissionMapper).delete(any());
            ArgumentCaptor<RolePermission> captor = ArgumentCaptor.forClass(RolePermission.class);
            verify(rolePermissionMapper, times(2)).insert(captor.capture());
            assertTrue(captor.getAllValues().stream().allMatch(rp -> rp.getRoleId() == 7L));
            assertEquals(Set.of(1L, 2L),
                    Set.copyOf(captor.getAllValues().stream().map(RolePermission::getPermissionId).toList()));
        }

        @Test
        @DisplayName("清空权限：只删不插，这是合法的（角色被收回全部能力）")
        void allowsEmptySet() {
            when(roleMapper.selectIdByName("TEACHER")).thenReturn(3L);

            service.updateRolePermissions("TEACHER", List.of());

            verify(rolePermissionMapper).delete(any());
            verify(rolePermissionMapper, never()).insert(any(RolePermission.class));
        }

        @Test
        @DisplayName("审计详情写 +新增 -移除，而不是整份矩阵")
        void recordsRoleDiff() {
            when(roleMapper.selectIdByName("REVIEWER")).thenReturn(4L);
            when(rolePermissionMapper.selectCodesByRole("REVIEWER"))
                    .thenReturn(List.of("chat:ask", "knowledge:review"));
            catalog("chat:ask", "knowledge:review", "knowledge:delete");

            service.updateRolePermissions("REVIEWER", List.of("chat:ask", "knowledge:delete"));

            assertEquals("角色 REVIEWER：+knowledge:delete -knowledge:review",
                    AuditDetailContext.get());
        }

        @Test
        @DisplayName("恢复默认：STUDENT 拿到预设的 6 项基础能力")
        void resetsToPreset() {
            when(roleMapper.selectIdByName("STUDENT")).thenReturn(1L);
            catalog("chat:ask", "chat:history", "memory:view",
                    "feedback:submit", "nav:view", "pending:submit");

            service.resetRolePermissions("STUDENT");

            verify(rolePermissionMapper).delete(any());
            verify(rolePermissionMapper, times(6)).insert(any(RolePermission.class));
        }

        @Test
        @DisplayName("恢复默认：ADMIN 走全量目录，不读预设表")
        void resetsAdminToAll() {
            when(roleMapper.selectIdByName("ADMIN")).thenReturn(1L);
            catalog("chat:ask", "nav:view");

            service.resetRolePermissions("ADMIN");

            verify(rolePermissionMapper, times(2)).insert(any(RolePermission.class));
        }
    }

    @Nested
    @DisplayName("账号权限")
    class UserPermissions {

        @Test
        @DisplayName("用户不存在时报错")
        void rejectsMissingUser() {
            when(userMapper.selectById(99L)).thenReturn(null);
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateUserPermissions(99L, List.of("chat:ask"), List.of()));
            assertTrue(e.getMessage().contains("用户不存在"));
        }

        @Test
        @DisplayName("超管不接受账号级例外：避免出现「超管被收回某项权限」的怪状态")
        void rejectsAdminTarget() {
            when(userMapper.selectById(1L)).thenReturn(user(1L, "admin"));
            when(userMapper.selectRoleNamesByUserId(1L)).thenReturn(List.of("ADMIN"));

            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateUserPermissions(1L, List.of(), List.of("chat:ask")));
            assertTrue(e.getMessage().contains("超级管理员"));
            verify(userPermissionMapper, never()).deleteByUserId(anyLong());
        }

        @Test
        @DisplayName("同一权限既授予又收回：报错，而不是让后写的那条生效")
        void rejectsGrantRevokeOverlap() {
            when(userMapper.selectById(2L)).thenReturn(user(2L, "zhangsan"));
            when(userMapper.selectRoleNamesByUserId(2L)).thenReturn(List.of("STUDENT"));
            catalog("chat:ask", "nav:view");

            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> service.updateUserPermissions(2L, List.of("chat:ask"), List.of("chat:ask")));
            assertTrue(e.getMessage().contains("既授予又收回"));
            verify(userPermissionMapper, never()).deleteByUserId(anyLong());
        }

        @Test
        @DisplayName("整组替换：清空后按 granted=1 / granted=0 分别写入")
        void replacesUserOverrides() {
            when(userMapper.selectById(2L)).thenReturn(user(2L, "zhangsan"));
            when(userMapper.selectRoleNamesByUserId(2L)).thenReturn(List.of("STUDENT"));
            catalog("chat:ask", "nav:view", "stats:view");

            service.updateUserPermissions(2L, List.of("stats:view"), List.of("nav:view"));

            verify(userPermissionMapper).deleteByUserId(2L);
            ArgumentCaptor<UserPermission> captor = ArgumentCaptor.forClass(UserPermission.class);
            verify(userPermissionMapper, times(2)).insert(captor.capture());
            List<UserPermission> rows = captor.getAllValues();
            assertEquals(1, rows.stream().filter(r -> r.getGranted() == 1).count());
            assertEquals(1, rows.stream().filter(r -> r.getGranted() == 0).count());
            assertEquals(3L, rows.stream().filter(r -> r.getGranted() == 1).findFirst().orElseThrow().getPermissionId());
        }

        @Test
        @DisplayName("账号权限审计比对最终生效集合，而不是罗列授予/收回动作")
        void recordsEffectiveDiff() {
            when(userMapper.selectById(2L)).thenReturn(user(2L, "zhangsan"));
            when(userMapper.selectRoleNamesByUserId(2L)).thenReturn(List.of("STUDENT"));
            catalog("chat:ask", "nav:view", "stats:view");
            // 改前：角色基础 2 项；改后：收回 nav:view、单独授予 stats:view
            when(permissionMapper.selectEffectiveCodes(2L))
                    .thenReturn(List.of("chat:ask", "nav:view"),
                            List.of("chat:ask", "stats:view"));

            service.updateUserPermissions(2L, List.of("stats:view"), List.of("nav:view"));

            assertEquals("账号 zhangsan（STUDENT）：+stats:view -nav:view",
                    AuditDetailContext.get());
        }
    }

    @Nested
    @DisplayName("有效权限")
    class Effective {

        @Test
        @DisplayName("超管直接拿全量目录，不查合并 SQL")
        void adminGetsAll() {
            catalog("chat:ask", "nav:view", "system:view");

            Set<String> codes = service.effectivePermissions(1L, "ADMIN");

            assertEquals(Set.of("chat:ask", "nav:view", "system:view"), codes);
            verify(permissionMapper, never()).selectEffectiveCodes(anyLong());
        }

        @Test
        @DisplayName("普通角色走库里的合并结果，顺序按 SQL 返回保持稳定")
        void normalRoleUsesMergeSql() {
            when(permissionMapper.selectEffectiveCodes(2L))
                    .thenReturn(List.of("chat:ask", "nav:view", "stats:view"));

            Set<String> codes = service.effectivePermissions(2L, "STUDENT");

            assertEquals(List.of("chat:ask", "nav:view", "stats:view"), new ArrayList<>(codes));
            verify(permissionMapper, never()).selectAllOrdered();
        }

        @Test
        @DisplayName("账号详情：超管不可编辑，生效权限等于全量")
        void userDetailForAdmin() {
            when(userMapper.selectById(1L)).thenReturn(user(1L, "admin"));
            when(userMapper.selectRoleNamesByUserId(1L)).thenReturn(List.of("ADMIN"));
            when(rolePermissionMapper.selectCodesByRole("ADMIN")).thenReturn(List.of());
            when(permissionMapper.selectGrantedCodes(1L)).thenReturn(List.of());
            when(permissionMapper.selectRevokedCodes(1L)).thenReturn(List.of());
            // 中文名来自 roles.label（自定义角色也走这条路）
            when(roleMapper.selectLabelByName("ADMIN")).thenReturn("超级管理员");
            catalog("chat:ask", "nav:view");

            UserPermissionVO vo = service.getUserPermissions(1L);

            assertFalse(vo.getEditable(), "超管的账号权限页应当是只读");
            assertEquals(List.of("chat:ask", "nav:view"), vo.getEffective());
            assertEquals("超级管理员", vo.getRoleLabel());
        }

        @Test
        @DisplayName("角色没有中文名时退回角色名，不显示 null")
        void fallsBackToRoleName() {
            when(userMapper.selectById(3L)).thenReturn(user(3L, "lab_admin"));
            when(userMapper.selectRoleNamesByUserId(3L)).thenReturn(List.of("LAB_ADMIN"));
            when(rolePermissionMapper.selectCodesByRole("LAB_ADMIN")).thenReturn(List.of());
            when(permissionMapper.selectGrantedCodes(3L)).thenReturn(List.of());
            when(permissionMapper.selectRevokedCodes(3L)).thenReturn(List.of());
            when(roleMapper.selectLabelByName("LAB_ADMIN")).thenReturn(null);
            catalog("chat:ask");

            UserPermissionVO vo = service.getUserPermissions(3L);

            assertEquals("LAB_ADMIN", vo.getRoleLabel());
        }
    }
}
