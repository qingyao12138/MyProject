package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class NavigationVO {

    private Long id;
    private String title;
    private String steps;
    private String materials;
    private String department;
    private String contact;
    private String source;
    private LocalDateTime createTime;
}