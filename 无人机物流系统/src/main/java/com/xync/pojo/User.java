package com.xync.pojo;

import lombok.Data;
import java.util.Date;

@Data // 自动生成get/set/toString
public class User {
    private Integer id;
    private String username;
    private String password;
    private String phone;
    private String email;
    private String address;
    private Integer roleId;
    private Integer status;
    private Date createTime;
    // 关联角色名称（方便页面显示，无需存入数据库）
    private String roleName;
}
