package org.example.demo.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DocumentVO {

    private Long id;
    private String filename;
    private String source;
    private Integer status;
    private String uploaderName;
    private LocalDateTime createTime;

    /**
     * 发文时间。从正文里抽出的明确日期，抽不到为 null。
     * 前端展示"资料新旧"要看这个，不能看 createTime——批量导入时入库时间是同一个时刻。
     */
    private java.time.LocalDate publishedAt;

    private String statusText;

    public void setStatus(Integer status) {
        this.status = status;
        switch (status) {
            case 0 -> this.statusText = "待审核";
            case 1 -> this.statusText = "已发布";
            case 2 -> this.statusText = "已下架";
            default -> this.statusText = "未知";
        }
    }
}