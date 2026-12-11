package org.example.demo;

import org.example.demo.entity.Department;
import org.example.demo.entity.User;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.mapper.PendingQuestionMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.service.UserService;
import org.example.demo.service.impl.DepartmentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 部门账号绑定的保护规则。
 * <p>
 * 这些规则不写测试的代价很具体：把部门管理员移出部门后，他的 department_id 变 null，
 * 而文档权限判定对「无部门的 DEPT_ADMIN」是直接拒绝——人还在岗却什么都看不到，
 * 只能改库恢复。绑定侧则要防住"把超管挂到部门"（超管本应全局视角）。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("部门账号绑定 / 移出")
class DepartmentServiceImplTest {

    @Mock
    private DepartmentMapper departmentMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private DocumentMapper documentMapper;
    @Mock
    private PendingQuestionMapper pendingQuestionMapper;
    @Mock
    private UserService userService;

    @InjectMocks
    private DepartmentServiceImpl service;

    private Department department;

    @BeforeEach
    void setUp() {
        department = new Department();
        department.setId(1L);
        department.setName("教务处");
        when(departmentMapper.selectById(1L)).thenReturn(department);
    }

    @Nested
    @DisplayName("绑定")
    class Bind {

        @Test
        @DisplayName("普通账号：写入部门归属")
        void bindsNormalAccount() {
            when(userMapper.selectById(10L)).thenReturn(user(10L, null));
            when(userMapper.selectRoleNamesByUserId(10L)).thenReturn(List.of("STUDENT"));

            service.bindAccount(1L, 10L);

            verify(userMapper).updateDepartment(10L, 1L);
        }

        @Test
        @DisplayName("已在本部门：拒绝，不做无意义的更新")
        void rejectsAlreadyBound() {
            when(userMapper.selectById(10L)).thenReturn(user(10L, 1L));

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> service.bindAccount(1L, 10L));

            assertEquals("该账号已在本部门", ex.getMessage());
            verify(userMapper, never()).updateDepartment(any(), any());
        }

        @Test
        @DisplayName("超级管理员：拒绝，超管是全局视角")
        void rejectsAdmin() {
            when(userMapper.selectById(10L)).thenReturn(user(10L, null));
            when(userMapper.selectRoleNamesByUserId(10L)).thenReturn(List.of("ADMIN"));

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> service.bindAccount(1L, 10L));

            assertTrue(ex.getMessage().contains("超级管理员"));
            verify(userMapper, never()).updateDepartment(any(), any());
        }

        @Test
        @DisplayName("账号不存在：拒绝")
        void rejectsMissingUser() {
            when(userMapper.selectById(99L)).thenReturn(null);

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> service.bindAccount(1L, 99L));

            assertEquals("账号不存在", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("移出")
    class Unbind {

        @Test
        @DisplayName("普通账号：清空部门归属")
        void unbindsNormalAccount() {
            when(userMapper.selectById(10L)).thenReturn(user(10L, 1L));
            when(userMapper.selectRoleNamesByUserId(10L)).thenReturn(List.of("TEACHER"));

            service.unbindAccount(1L, 10L);

            verify(userMapper).updateDepartment(10L, null);
        }

        @Test
        @DisplayName("部门管理员：拒绝，避免人失去全部文档权限")
        void rejectsDeptAdmin() {
            when(userMapper.selectById(10L)).thenReturn(user(10L, 1L));
            when(userMapper.selectRoleNamesByUserId(10L)).thenReturn(List.of("DEPT_ADMIN"));

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> service.unbindAccount(1L, 10L));

            assertTrue(ex.getMessage().contains("部门管理员"));
            verify(userMapper, never()).updateDepartment(any(), any());
        }

        @Test
        @DisplayName("不属于本部门：拒绝，防止误操作别的部门")
        void rejectsOtherDepartment() {
            when(userMapper.selectById(10L)).thenReturn(user(10L, 2L));

            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> service.unbindAccount(1L, 10L));

            assertEquals("该账号不属于本部门", ex.getMessage());
        }
    }

    private User user(Long id, Long departmentId) {
        User user = new User();
        user.setId(id);
        user.setUsername("u" + id);
        user.setDepartmentId(departmentId);
        user.setDeleted(0);
        return user;
    }
}
