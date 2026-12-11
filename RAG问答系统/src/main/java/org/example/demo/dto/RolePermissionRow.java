package org.example.demo.dto;

import lombok.Data;

/**
 * 角色权限矩阵的一行（Mapper 直出，codes 为逗号拼接的权限码）。
 */
@Data
public class RolePermissionRow {

    private String role;

    private String codes;
}
