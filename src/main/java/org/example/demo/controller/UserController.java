package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.annotation.AuditLog;
import org.example.demo.common.Result;
import org.example.demo.service.UserService;
import org.example.demo.vo.UserVO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/info")
    public Result<UserVO> getUserInfo(Authentication authentication) {
        // 从JWT中获取用户ID（后续通过过滤器设置）
        Long userId = (Long) authentication.getPrincipal();
        UserVO userVO = userService.getUserInfo(userId);
        return Result.success(userVO);
    }

    /**
     * 修改密码。
     * <p>
     * 这里故意把校验失败统一成 400 带具体文案：改密码是低频操作，
     * 用户需要知道"到底哪条规则没过"，而不是一个笼统的"系统内部错误"。
     */
    @AuditLog(module = "USER", action = "修改密码")
    @PostMapping("/password")
    public Result<Void> changePassword(@RequestBody Map<String, String> body, Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        try {
            userService.changePassword(userId, body.get("oldPassword"), body.get("newPassword"));
            return Result.success(null);
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }
}