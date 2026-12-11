package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.common.AuthException;
import org.example.demo.dto.LoginRequest;
import org.example.demo.dto.CreateUserRequest;
import org.example.demo.dto.RegisterRequest;
import org.example.demo.entity.Department;
import org.example.demo.entity.User;
import org.example.demo.entity.UserRole;
import org.example.demo.mapper.UserMapper;
import org.example.demo.mapper.DepartmentMapper;
import org.example.demo.mapper.RoleMapper;
import org.example.demo.mapper.UserRoleMapper;
import org.example.demo.service.PermissionService;
import org.example.demo.service.UserService;
import org.example.demo.util.AuditDetailContext;
import org.example.demo.util.JwtUtil;
import org.example.demo.vo.LoginVO;
import org.example.demo.vo.UserVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    /** 连续失败多少次后锁定。5 次是「够挡爆破、又不至于手滑就锁」的折中 */
    private static final int MAX_LOGIN_FAILURES = 5;

    /** 锁定时长（分钟）。15 分钟能显著拖慢爆破，又不至于让用户等到放弃 */
    private static final int LOCK_MINUTES = 15;

    /**
     * 超级管理员只能由初始部署创建：界面既不能新增，也不能把别的账号改成它。
     * 唯一性由部署脚本保证，接口这里只负责"不许从界面再造一个"。
     */
    private static final String INIT_ONLY_ROLE = "ADMIN";

    /** 学校管理员 / 系统管理员是岗位角色，每个最多 3 个账号（避免一人一套、责任不清） */
    private static final Set<String> LIMITED_ROLES = Set.of("SCHOOL_ADMIN", "SYSTEM_ADMIN");
    private static final int ROLE_ACCOUNT_LIMIT = 3;

    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RoleMapper roleMapper;
    private final DepartmentMapper departmentMapper;
    private final PermissionService permissionService;

    /**
     * 注册邀请码：留空表示开放注册（本地演示）；生产环境配置后，
     * 没有邀请码的注册一律拒绝，避免批量账号绕过问答限流（测评 SEC-11）。
     */
    @Value("${app.register.invite-code:}")
    private String registerInviteCode;

    // 角色白名单不再写死：角色现在是数据（支持自定义），
    // 创建/筛选时统一查 roles 表判断是否存在，见 requireRoleId()

    @Override
    public LoginVO login(LoginRequest request) {
        // 查询用户
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername())
        );
        // 用户不存在也统一报「用户名或密码错误」，避免账号枚举
        if (user == null) {
            throw new AuthException("用户名或密码错误");
        }

        // 账号级锁定检查。IP 限流（ApiRateLimitFilter）只能挡住同一地址的高频尝试，
        // 换 IP 的慢速爆破要靠这里的账号维度计数
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now())) {
            long minutes = Math.max(1,
                    Duration.between(LocalDateTime.now(), user.getLockedUntil()).toMinutes() + 1);
            throw new AuthException("登录失败次数过多，账号已锁定，请 " + minutes + " 分钟后再试");
        }

        // 被禁用的账号不允许登录（status: 1 正常，0 禁用）
        if (user.getStatus() != null && user.getStatus() != 1) {
            throw new AuthException("账号已被禁用，请联系管理员");
        }

        // 校验密码
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            recordLoginFailure(user);
            throw new AuthException("用户名或密码错误");
        }

        // 登录成功：清掉历史失败计数和已过期的锁定标记。
        // 只在确有脏数据时才写库，正常登录不产生额外 UPDATE
        if ((user.getFailedAttempts() != null && user.getFailedAttempts() > 0)
                || user.getLockedUntil() != null) {
            user.setFailedAttempts(0);
            user.setLockedUntil(null);
            userMapper.updateById(user);
        }

        // 查询角色
        List<String> roles = userMapper.selectRoleNamesByUserId(user.getId());
        String role = roles.isEmpty() ? "STUDENT" : roles.get(0);

        // 生成token
        String token = jwtUtil.generateToken(
                user.getId(), user.getUsername(), role, user.getTokenVersion());

        // 返回
        LoginVO vo = new LoginVO();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRole(role);
        vo.setToken(token);
        vo.setPermissions(permissionService.effectivePermissions(user.getId(), role)
                .stream().toList());
        return vo;
    }

    /**
     * 记录一次登录失败。达到阈值即锁定，并把计数清零——
     * 清零是为了解锁后重新给满 5 次机会，而不是「解锁后只差一次又锁」。
     */
    private void recordLoginFailure(User user) {
        int attempts = (user.getFailedAttempts() == null ? 0 : user.getFailedAttempts()) + 1;
        if (attempts >= MAX_LOGIN_FAILURES) {
            user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MINUTES));
            user.setFailedAttempts(0);
        } else {
            user.setFailedAttempts(attempts);
        }
        userMapper.updateById(user);
    }

    /**
     * 密码强度：至少 8 位，且同时包含字母和数字。
     * <p>
     * 不强制特殊字符——校园用户是学生，规则太苛刻会被写在纸上或直接忘掉；
     * 8 位字母数字已能挡住绝大多数弱口令。注册与改密共用同一规则，
     * 避免出现「注册时能设弱密码、改密时又不让改回去」的不一致。
     */
    private void validatePasswordStrength(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("密码至少 8 位");
        }
        if (!password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw new IllegalArgumentException("密码需同时包含字母和数字");
        }
    }

    @Override
    public void register(RegisterRequest request) {
        // 配置了邀请码就必须匹配：否则批量注册会变成"绕过聊天限额"的入口
        if (registerInviteCode != null && !registerInviteCode.isBlank()
                && !registerInviteCode.equals(request.getInviteCode())) {
            throw new IllegalArgumentException("邀请码不正确，请联系管理员获取");
        }

        // 检查用户名是否已存在
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername())
        );
        if (count > 0) {
            throw new RuntimeException("用户名已存在");
        }

        // 注册也必须过强度校验：否则可以先注册弱口令账号，再靠它长期登录
        validatePasswordStrength(request.getPassword());

        // 创建用户
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setStudentNumber(request.getStudentNumber());
        user.setEmail(request.getEmail());
        user.setStatus(1);
        userMapper.insert(user);

        // 分配学生角色
        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(1L); // STUDENT
        userRoleMapper.insert(userRole);
    }

    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new IllegalArgumentException("原密码不正确");
        }
        validatePasswordStrength(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        // 改密后旧令牌必须失效：否则密码泄露时改了密码也挡不住已签发的令牌
        bumpTokenVersion(user);
        userMapper.updateById(user);
    }

    @Override
    public UserVO getUserInfo(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new RuntimeException("用户不存在");
        }

        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setStudentNumber(user.getStudentNumber());
        vo.setEmail(user.getEmail());
        vo.setStatus(user.getStatus());
        vo.setCreateTime(user.getCreateTime());
        List<String> roles = userMapper.selectRoleNamesByUserId(userId);
        String role = roles.isEmpty() ? "STUDENT" : roles.get(0);
        vo.setRoleName(role);
        // 中文名以 roles.label 为准（自定义角色也能显示），查不到退回角色名
        String roleLabel = roleMapper.selectLabelByName(role);
        vo.setRoleLabel(roleLabel == null || roleLabel.isBlank() ? role : roleLabel);
        // 部门信息：知识库页据此显示「本部门 / 全校共享」筛选，
        // 侧栏与个人资料也要显示所属部门
        if (user.getDepartmentId() != null) {
            vo.setDepartmentId(user.getDepartmentId());
            org.example.demo.entity.Department department =
                    departmentMapper.selectById(user.getDepartmentId());
            vo.setDepartmentName(department == null ? null : department.getName());
        }
        vo.setPermissions(permissionService.effectivePermissions(userId, role)
                .stream().toList());
        return vo;
    }
    /* ---------------- 用户管理 ---------------- */

    @Override
    public Page<UserVO> listUsers(String keyword, String role, int page, int size) {
        if (role != null && !role.isBlank() && roleMapper.selectIdByName(role) == null) {
            throw new IllegalArgumentException("未知角色：" + role);
        }
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        long total = userMapper.countUserPage(keyword, role);
        List<UserVO> records = userMapper.selectUserPage(
                keyword, role, safeSize, (safePage - 1) * safeSize);
        Page<UserVO> result = new Page<>(safePage, safeSize);
        result.setTotal(total);
        result.setRecords(records);
        return result;
    }

    @Override
    @Transactional
    public void createUser(CreateUserRequest request) {
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        if (username.isEmpty()) {
            throw new IllegalArgumentException("账号不能为空");
        }
        if (username.length() > 50) {
            throw new IllegalArgumentException("账号过长（≤50 字）");
        }
        String role = request.getRole() == null ? "" : request.getRole().trim().toUpperCase();
        Long roleId = role.isEmpty() ? null : roleMapper.selectIdByName(role);
        if (roleId == null) {
            throw new IllegalArgumentException("角色不存在：" + request.getRole());
        }
        if (INIT_ONLY_ROLE.equals(role)) {
            throw new IllegalArgumentException("超级管理员只能由系统初始化创建，不能在界面新增");
        }
        if (LIMITED_ROLES.contains(role) && userMapper.countByRole(role) >= ROLE_ACCOUNT_LIMIT) {
            throw new IllegalArgumentException(roleLabelOf(role)
                    + "最多 " + ROLE_ACCOUNT_LIMIT + " 个账号，已达上限，请先清理或改为其他角色");
        }
        validatePasswordStrength(request.getPassword());
        Long dup = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (dup > 0) {
            throw new IllegalArgumentException("用户名已存在：" + username);
        }

        // 只有部门管理员绑部门：教师/审核员/观察员不属于部门体系，
        // 误传 departmentId 直接忽略而不是报错（前端联动可能留残值）
        Long departmentId = null;
        if ("DEPT_ADMIN".equals(role)) {
            if (request.getDepartmentId() == null) {
                throw new IllegalArgumentException("部门管理员必须选择部门");
            }
            if (departmentMapper.selectById(request.getDepartmentId()) == null) {
                throw new IllegalArgumentException("部门不存在");
            }
            departmentId = request.getDepartmentId();
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(username + "@school.local");
        user.setStatus(1);
        user.setDepartmentId(departmentId);
        userMapper.insert(user);

        UserRole userRole = new UserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(roleId);
        userRoleMapper.insert(userRole);
    }

    @Override
    public void setStatus(Long userId, Integer status, Long operatorId) {
        if (status == null || (status != 0 && status != 1)) {
            throw new IllegalArgumentException("status 只允许 0（禁用）/1（启用）");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        if (status == 0 && userId.equals(operatorId)) {
            throw new IllegalArgumentException("不能禁用自己的账号");
        }
        if (status == 0) {
            List<String> roles = userMapper.selectRoleNamesByUserId(userId);
            if (roles.contains("ADMIN") && userMapper.countActiveByRole("ADMIN") <= 1) {
                // 禁用最后一个超管等于系统失去管理入口，且没有自助恢复路径
                throw new IllegalArgumentException("不能禁用最后一个启用的超级管理员");
            }
        }
        user.setStatus(status);
        // 禁用/启用都 +1：禁用立即踢下线，启用后旧令牌也不该复活
        bumpTokenVersion(user);
        userMapper.updateById(user);
    }

    /**
     * 改角色与部门。改完**不需要**让用户重新登录：JwtAuthenticationFilter 每个请求
     * 都回库读角色与权限，菜单下一次刷新就对。前端 localStorage 里的 role 只是缓存，
     * 后端鉴权从不采信它。
     */
    @Override
    @Transactional
    public void updateUserRole(Long userId, String role, Long departmentId, Long operatorId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        List<String> currentRoles = userMapper.selectRoleNamesByUserId(userId);
        if (currentRoles.contains("ADMIN")) {
            // 和「超管不可配置权限」保持一致：超管的角色也不能被改，
            // 否则一次误操作就可能让系统失去唯一的管理入口
            throw new IllegalArgumentException("超级管理员的角色不可修改");
        }

        String target = role == null ? "" : role.trim().toUpperCase();
        if (target.isEmpty()) {
            throw new IllegalArgumentException("请选择角色");
        }
        Long roleId = roleMapper.selectIdByName(target);
        if (roleId == null) {
            throw new IllegalArgumentException("角色不存在：" + target);
        }
        if (INIT_ONLY_ROLE.equals(target)) {
            throw new IllegalArgumentException("不能把账号改成超级管理员，它只能由系统初始化创建");
        }
        // 已经是该角色的（比如只改部门），不再重复占名额
        if (LIMITED_ROLES.contains(target) && !currentRoles.contains(target)
                && userMapper.countByRole(target) >= ROLE_ACCOUNT_LIMIT) {
            throw new IllegalArgumentException(roleLabelOf(target)
                    + "最多 " + ROLE_ACCOUNT_LIMIT + " 个账号，已达上限，请先清理或改为其他角色");
        }

        Long targetDept = null;
        if (departmentId != null) {
            if (departmentMapper.selectById(departmentId) == null) {
                throw new IllegalArgumentException("部门不存在");
            }
            targetDept = departmentId;
        }
        if ("DEPT_ADMIN".equals(target) && targetDept == null) {
            throw new IllegalArgumentException("部门管理员必须选择部门");
        }

        String oldRole = currentRoles.isEmpty() ? "无" : currentRoles.get(0);
        String oldDeptName = departmentNameOrNone(user.getDepartmentId());
        user.setDepartmentId(targetDept);
        userMapper.updateById(user);

        userRoleMapper.delete(new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId));
        UserRole userRole = new UserRole();
        userRole.setUserId(userId);
        userRole.setRoleId(roleId);
        userRoleMapper.insert(userRole);

        // 审计详情写「旧 → 新」：参数里只有 userId 和目标角色，
        // 看不出改之前是什么，出事时无法判断该恢复成哪个角色
        AuditDetailContext.set("账号 " + user.getUsername()
                + "：角色 " + oldRole + " → " + target
                + "；部门 " + oldDeptName + " → " + departmentNameOrNone(targetDept));
        log.info("账号角色已修改：operator={}，userId={}（{}），{} → {}，部门={}",
                operatorId, userId, user.getUsername(), oldRole, target, targetDept);
    }

    @Override
    public String resetPassword(Long userId) {        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        String temp = randomPassword();
        user.setPassword(passwordEncoder.encode(temp));
        // 一并解锁：忘记密码导致的锁定不该在重置后继续拦人
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        // 重置密码同时踢掉所有旧会话
        bumpTokenVersion(user);
        userMapper.updateById(user);
        return temp;
    }

    @Override
    public void logout(Long userId) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            return;
        }
        bumpTokenVersion(user);
        userMapper.updateById(user);
        log.info("用户主动登出，令牌已失效：userId={}，username={}", userId, user.getUsername());
    }

    /** 令牌版本 +1：配合 JwtAuthenticationFilter 的比对，让所有旧令牌立即失效 */
    private void bumpTokenVersion(User user) {
        int current = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        user.setTokenVersion(current + 1);
    }

    /** 部门名用于审计详情；无部门写「无」，部门被删但 id 还在时写 #id，不吞信息 */
    private String departmentNameOrNone(Long departmentId) {
        if (departmentId == null) {
            return "无";
        }
        Department department = departmentMapper.selectById(departmentId);
        return department == null ? "#" + departmentId : department.getName();
    }

    /** 角色中文名，提示语里用；查不到退回角色代码 */
    private String roleLabelOf(String role) {
        String label = roleMapper.selectLabelByName(role);
        return label == null || label.isBlank() ? role : label;
    }

    /** 16 位随机密码，剔除易混淆字符（0/O/1/l/I），保证满足 8 位+字母数字策略 */
    private String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}