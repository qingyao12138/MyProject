package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 账号级权限例外：在角色继承的基础上单独授予或收回某一项。
 * <p>
 * granted = 1 额外授予（角色没有，但这个人需要）；
 * granted = 0 从角色继承中收回（角色有，但这个人不该有）。
 * 有效权限 =（角色权限 ∪ 授予）− 收回。
 */
@Data
@TableName("user_permissions")
public class UserPermission {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long permissionId;

    /** 1 授予 / 0 收回 */
    private Integer granted;

    private LocalDateTime createTime;
}
