package org.example.demo.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.dto.LoginRequest;
import org.example.demo.dto.RegisterRequest;
import org.example.demo.service.UserService;
import org.example.demo.util.AuthUtils;
import org.example.demo.vo.LoginVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @AuditLog(module = "AUTH", action = "登录")
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        LoginVO loginVO = userService.login(request);
        return Result.success(loginVO);
    }

    /**
     * 主动登出。JWT 本身无状态，服务端通过令牌版本 +1 让旧 token 立即失效，
     * 而不是只靠前端删 localStorage（那对已泄露的令牌没有任何作用）。
     */
    @AuditLog(module = "AUTH", action = "登出")
    @PostMapping("/logout")
    public Result<Void> logout(Authentication authentication) {
        userService.logout(AuthUtils.userId(authentication));
        return Result.success();
    }

    @AuditLog(module = "AUTH", action = "注册")
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterRequest request) {
        userService.register(request);
        return Result.success();
    }
}