package org.example.demo.dto;

import lombok.Data;

import java.util.List;

@Data
public class UserPermissionRequest {

    /** 额外授予的权限码 */
    private List<String> granted;

    /** 从角色继承中收回的权限码 */
    private List<String> revoked;
}
