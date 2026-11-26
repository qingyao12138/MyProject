package org.example.demo.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.example.demo.dto.CreateUserRequest;
import org.example.demo.dto.LoginRequest;
import org.example.demo.dto.RegisterRequest;
import org.example.demo.vo.LoginVO;
import org.example.demo.vo.UserVO;

public interface UserService {

    LoginVO login(LoginRequest request);

    void register(RegisterRequest request);

    UserVO getUserInfo(Long userId);

    /**
     * 修改密码。校验旧密码是为了防止"token 被别人拿到就能改密码"，
     * 改完前端要清 token 重新登录——旧 token 在有效期内仍然可用，不清等于没改。
     */
    void changePassword(Long userId, String oldPassword, String newPassword);

    /** 主动登出：令牌版本 +1，该账号此前签发的所有令牌立即失效 */
    void logout(Long userId);

    /* ---------------- 用户管理（仅超管，见 AdminUserController） ---------------- */

    /** 分页列表（用户名模糊 + 角色筛选），联表带部门名 */
    Page<UserVO> listUsers(String keyword, String role, int page, int size);

    /**
     * 创建指定角色的账号。密码规则与注册一致；
     * DEPT_ADMIN 必须带部门，其余角色忽略 departmentId。
     */
    void createUser(CreateUserRequest request);

    /**
     * 启用/禁用。两条保护：不能禁用自己；不能禁用最后一个启用的超级管理员。
     */
    void setStatus(Long userId, Integer status, Long operatorId);

    /**
     * 改角色与归属部门。
     * <p>
     * 三条保护：超管账号的角色不可改（避免把自己或最后一个超管降级）；
     * 目标角色必须存在；改成 DEPT_ADMIN 时必须绑定部门。
     * 改完不需要重新登录——角色与权限每次请求都从库里读。
     */
    void updateUserRole(Long userId, String role, Long departmentId, Long operatorId);

    /**
     * 重置密码为随机强密码（只返回一次），并清零失败计数与锁定。
     *
     * @return 新密码明文（调用方负责只展示一次）
     */
    String resetPassword(Long userId);
}