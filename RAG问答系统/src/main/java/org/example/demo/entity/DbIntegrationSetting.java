package org.example.demo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据库接入的唯一一行开关（id 固定为 1）。
 *
 * <p>为什么要落库而不是内存：管理员在页面上「启用」之后，后端重启、容器重建都不该把这个决定丢掉；
 * 而且它是一个需要审计的动作，谁在什么时候开的，要能查。</p>
 */
@Data
@TableName("db_integration_settings")
public class DbIntegrationSetting {

    @TableId(type = IdType.INPUT)
    private Integer id;

    /** 是否启用。关闭时接入接口一律拒绝，页面上按钮不可点 */
    private Boolean enabled;

    /** 最后一次改这个开关的人 */
    private Long updatedBy;

    private LocalDateTime updatedAt;
}
