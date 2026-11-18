package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.demo.common.AuthException;
import org.example.demo.dto.LoginRequest;
import org.example.demo.dto.RegisterRequest;
import org.example.demo.entity.User;
import org.example.demo.entity.UserRole;
import org.example.demo.mapper.UserMapper;
import org.example.demo.mapper.UserRoleMapper;
import org.example.demo.service.UserService;
import org.example.demo.util.JwtUtil;
import org.example.demo.vo.LoginVO;
import org.example.demo.vo.UserVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    /** 连续失败多少次后锁定。5 次是「够挡爆破、又不至于手滑就锁」的折中 */
    private static final int MAX_LOGIN_FAILURES = 5;

    /** 锁定时长（分钟）。15 分钟能显著拖慢爆破，又不至于让用户等到放弃 */
    private static final int LOCK_MINUTES = 15;

    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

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
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), role);

        // 返回
        LoginVO vo = new LoginVO();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRole(role);
        vo.setToken(token);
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
        return vo;
    }
}