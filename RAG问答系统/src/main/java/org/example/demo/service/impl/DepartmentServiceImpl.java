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
import org.example.demo.enums.DepartmentCategory;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.DocumentMapper;
import org.example.demo.mapper.PendingQuestionMapper;
import org.example.demo.mapper.RoleMapper;
import org.example.demo.mapper.UserMapper;
import org.example.demo.mapper.UserRoleMapper;
import org.example.demo.dto.CreateUserRequest;
import org.example.demo.service.DepartmentService;
import org.example.demo.service.UserService;
import org.example.demo.util.AuditDetailContext;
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
    private final DocumentMapper documentMapper;
    private final PendingQuestionMapper pendingQuestionMapper;
    private final UserService userService;

    @Override
    public List<DepartmentVO> list() {
        List<DepartmentVO> list = departmentMapper.selectWithStats();
        // 管理员账号名单独查：联进统计 SQL 会让「一部门多账号」时的聚合变复杂，
        // 而部门数量是几十条的量级，逐部门查一次可接受
        for (DepartmentVO vo : list) {
            vo.setAdminName(departmentMapper.selectAdminName(vo.getId()));
            vo.setAdminCount(departmentMapper.countAdmins(vo.getId()));
            // 中文名由枚举统一给出，前端不需要再维护一张 code→中文 的映射表
            vo.setCategoryLabel(DepartmentCategory.labelOf(vo.getCategory()));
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
        // 未传分类按行政机构兜底：官网的部门绝大多数是行政机构，
        // 这样接口对老调用方保持兼容，又不会留下 NULL 分类的孤条
        department.setCategory(resolveCategory(request.getCategory()));
        departmentMapper.insert(department);
        log.info("部门创建：{}（id={}，分类={}）", name, department.getId(), department.getCategory());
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
        department.setCategory(resolveCategory(request.getCategory()));
        departmentMapper.updateById(department);
    }

    /** 分类码校验与兜底，见 DepartmentRequest.category 的说明 */
    private String resolveCategory(String code) {
        DepartmentCategory category = DepartmentCategory.of(code);
        return category == null ? DepartmentCategory.ADMIN.name() : category.name();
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
    public String createAdmin(Long departmentId, CreateDepartmentAdminRequest request) {
        Department department = requireDepartment(departmentId);
        // 复用用户管理的通用创建逻辑（角色白名单/密码强度/用户名唯一都在那里），
        // 部门管理页只是"DEPT_ADMIN + 固定部门"的快捷入口。
        // 支持一部门多账号：答疑多人轮值时各用各的，审计日志能区分操作人。
        CreateUserRequest createRequest = new CreateUserRequest();
        createRequest.setUsername(request.getUsername());
        createRequest.setPassword(request.getPassword());
        createRequest.setRole("DEPT_ADMIN");
        createRequest.setDepartmentId(departmentId);
        userService.createUser(createRequest);

        String username = createRequest.getUsername().trim();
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

    @Override
    public List<org.example.demo.vo.DepartmentAccountVO> listAccounts(Long departmentId) {
        requireDepartment(departmentId);
        return userMapper.selectDepartmentAccounts(departmentId);
    }

    @Override
    public List<org.example.demo.vo.DepartmentAccountVO> listCandidates(Long departmentId, String keyword) {
        requireDepartment(departmentId);
        String kw = keyword == null ? null : keyword.trim();
        return userMapper.selectDepartmentCandidates(
                departmentId, kw == null || kw.isEmpty() ? null : kw);
    }

    @Override
    @Transactional
    public void bindAccount(Long departmentId, Long userId) {
        Department department = requireDepartment(departmentId);
        User user = requireActiveUser(userId);
        if (departmentId.equals(user.getDepartmentId())) {
            throw new IllegalArgumentException("该账号已在本部门");
        }
        if (userMapper.selectRoleNamesByUserId(userId).contains("ADMIN")) {
            throw new IllegalArgumentException("超级管理员是全局视角，不归属任何部门");
        }
        String oldDeptName = user.getDepartmentId() == null
                ? "无" : departmentName(user.getDepartmentId());
        // updateById 默认忽略 null 字段，解绑时写不进去；用专用 UPDATE 显式置值
        userMapper.updateDepartment(userId, departmentId);
        // 审计详情：接口参数只有两个 id，写「谁从哪转到哪」才有追溯价值
        AuditDetailContext.set("账号 " + user.getUsername() + " 加入部门 " + department.getName()
                + "（原：" + oldDeptName + "）");
        log.info("账号绑定部门：{} -> {}（部门 {}）", user.getUsername(), department.getName(), departmentId);
    }

    @Override
    @Transactional
    public void unbindAccount(Long departmentId, Long userId) {
        Department department = requireDepartment(departmentId);
        User user = requireActiveUser(userId);
        if (!departmentId.equals(user.getDepartmentId())) {
            throw new IllegalArgumentException("该账号不属于本部门");
        }
        if (userMapper.selectRoleNamesByUserId(userId).contains("DEPT_ADMIN")) {
            throw new IllegalArgumentException(
                    "部门管理员不能直接移出部门：先在「用户管理」改成其他角色，否则他会失去本部门全部文档与答疑权限");
        }
        userMapper.updateDepartment(userId, null);
        AuditDetailContext.set("账号 " + user.getUsername() + " 移出部门 " + department.getName());
        log.info("账号移出部门：{}（原部门 {}）", user.getUsername(), departmentId);
    }

    private String departmentName(Long departmentId) {
        Department department = departmentMapper.selectById(departmentId);
        return department == null ? "#" + departmentId : department.getName();
    }

    private User requireActiveUser(Long userId) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw new IllegalArgumentException("账号不存在");
        }
        return user;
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

}
