package org.example.demo.vo;

import lombok.Data;

@Data
public class LoginVO {

    private Long userId;
    private String username;
    private String role;
    private String token;

    /**
     * 登录时的有效权限码。前端据此渲染菜单与按钮；
     * 权限配置页改动后前端会重新拉 /api/user/info 刷新，
     * 后端鉴权本身不依赖这份快照（每次请求都从库里取）。
     */
    private java.util.List<String> permissions;
}