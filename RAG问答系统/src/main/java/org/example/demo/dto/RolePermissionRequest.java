package org.example.demo.dto;

import lombok.Data;

import java.util.List;

@Data
public class RolePermissionRequest {

    /** 该角色应拥有的权限码全集（整组替换，不是增量） */
    private List<String> permissions;
}
