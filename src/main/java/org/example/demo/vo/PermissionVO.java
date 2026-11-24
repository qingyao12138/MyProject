package org.example.demo.vo;

import lombok.Data;

@Data
public class PermissionVO {

    private String code;

    private String name;

    /** 模块键：chat / knowledge / pending / ops / admin */
    private String module;

    /** 模块中文名，前端直接分组展示，避免前后端各维护一份映射 */
    private String moduleName;

    private String description;

    private Integer sort;
}
