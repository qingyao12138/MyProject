package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserVO {

    private Long id;
    private String username;
    private String studentNumber;
    private String email;
    private Integer status;
    private LocalDateTime createTime;
}