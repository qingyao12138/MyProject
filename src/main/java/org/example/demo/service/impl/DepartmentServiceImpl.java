package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.dto.CreateDepartmentAdminRequest;
import org.example.demo.dto.DepartmentRequest;
import org.example.demo.entity.Department;
import org.example.demo.entity.Document;
import org.example.demo.entity.PendingQuestion;
import org.example.demo.entity.User;
import org.example.demo.entity.UserRole;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.mapper.PendingQuestionMapper;
import org.example.demo.mapper.RoleMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.mapper.UserRoleMapper;
import org.example.demo.service.DepartmentService;
import org.example.demo.vo.DepartmentVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepartmentServiceImpl implements DepartmentService {

    private final DepartmentMapper departmentMapper;
    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
    private final DocumentMapper documentMapper;
    private final PendingQuestionMapper pendingQuestionMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public List<DepartmentVO> list() {
        List<DepartmentVO> list = departmentMapper.selectWithStats();
        // 管理员账号名单独查：联进统计 SQL 会让「一部门多账号」时的聚合变复杂，
        // 而部门数量是几十条的量级，逐部门查一次可接受
        for (DepartmentVO vo : list) {
            vo.setAdminName(departmentMapper.selectAdminName(vo.getId()));
        }
        return list;
    }

    @Override
    public void create(DepartmentRequest request) {
        String name = requireName(request);
        Long dup = departmentMapper.selectCount(
                new LambdaQueryWrapper<Department>().eq(Department::getName, name));
        if (dup > 0) {
            throw new IllegalArgumentException("部门已存在：" + name);
        }
        Department department = new Department();
        department.setName(name);
        department.setContact(request.getContact());
        departmentMapper.insert(department);
        log.info("部门创建：{}（id={}）", name, department.getId());
    }

    @Override
    public void update(Long id, DepartmentRequest request) {
        Department department = requireDepartment(id);
        String name = requireName(request);
        Long dup = departmentMapper.selectCount(
                new LambdaQueryWrapper<Department>()
                        .eq(Department::getName, name)
                        .ne(Department::getId, id));
        if (dup > 0) {
            throw new IllegalArgumentException("部门名已被占用：" + name);
        }
        department.setName(name);
        department.setContact(request.getContact());
        departmentMapper.updateById(department);
    }

    @Override
    public void delete(Long id) {
        requireDepartment(id);
        Long docCount = documentMapper.selectCount(
                new LambdaQueryWrapper<Document>().eq(Document::getDepartmentId, id));
        Long pendingCount = pendingQuestionMapper.selectCount(
                new LambdaQueryWrapper<PendingQuestion>()
                        .eq(PendingQuestion::getChosenDepartmentId, id)
                        .eq(PendingQuestion::getStatus, 0));
        if (docCount > 0 || pendingCount > 0) {
            throw new IllegalArgumentException(
                    "部门下还有 " + docCount + " 篇文档、" + pendingCount
                            + " 条待解答问题，先转移或关闭后再删除");
        }
        departmentMapper.deleteById(id);
        log.info("部门删除（软删）：id={}", id);
    }

    @Override
    @Transactional
    public String createAdmin(Long departmentId, CreateDepartmentAdminRequest request) {
        Department department = requireDepartment(departmentId);
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        if (username.isEmpty()) {
            throw new IllegalArgumentException("账号不能为空");
        }
        validatePassword(request.getPassword());

        // 一部门一个管理员：已有则提示先处理旧账号
        String existing = departmentMapper.selectAdminName(departmentId);
        if (existing != null) {
            throw new IllegalArgumentException(
                    "该部门已有管理员账号 " + existing + "，如需更换请先禁用旧账号");
        }

        Long dup = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (dup > 0) {
            throw new IllegalArgumentException("用户名已存在：" + username);
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(username + "@dept.local");
        user.setStatus(1);
        user.setDepartmentId(departmentId);
        userMapper.insert(user);

        Long roleId = roleMapper.selectIdByName("DEPT_ADMIN");
        if (roleId == null) {
            throw new IllegalStateException("DEPT_ADMIN 角色不存在，检查迁移脚本是否执行");
        }
        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(roleId);
        userRoleMapper.insert(userRole);

        log.info("部门管理员创建：{} -> {}（部门 {}）", username, department.getName(), departmentId);
        return username;
    }

    @Override
    public Long departmentOf(Long userId) {
        if (userId == null) {
            return null;
        }
        User user = userMapper.selectById(userId);
        return user == null ? null : user.getDepartmentId();
    }

    private Department requireDepartment(Long id) {
        Department department = id == null ? null : departmentMapper.selectById(id);
        if (department == null) {
            throw new IllegalArgumentException("部门不存在");
        }
        return department;
    }

    private String requireName(DepartmentRequest request) {
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("部门名不能为空");
        }
        if (name.length() > 100) {
            throw new IllegalArgumentException("部门名过长（≤100 字）");
        }
        return name;
    }

    /**
     * 与 UserServiceImpl.validatePasswordStrength 保持一致（那边是 private，
     * 注册/改密/建部门账号三条路径必须同一规则，改规则时两处一起改）。
     */
    private void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("密码至少 8 位");
        }
        if (!password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw new IllegalArgumentException("密码需同时包含字母和数字");
        }
    }
}
