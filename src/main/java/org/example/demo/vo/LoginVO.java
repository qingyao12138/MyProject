package org.example.demo.vo;

import lombok.Data;

@Data
public class LoginVO {

    private Long userId;
    private String username;
    private String role;
    private String token;
}