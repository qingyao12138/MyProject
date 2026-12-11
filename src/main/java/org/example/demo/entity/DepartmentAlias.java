package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 部门别名：导航/文档里的口头叫法 → 正式部门。
 * <p>
 * 只收高置信的同一机构不同叫法（如「后勤管理处」=「后勤保障与安全保卫处」），
 * 需要人工确认的推测不进表。
 */
@Data
@TableName("department_alias")
public class DepartmentAlias {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String alias;

    private Long departmentId;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;
}
