package org.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /** 注册邀请码：服务端配置了 app.register.invite-code 时必填（防止批量注册薅模型额度） */
    private String inviteCode;

    private String studentNumber;

    private String email;
}