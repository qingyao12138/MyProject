package org.example.demo.service;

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
}