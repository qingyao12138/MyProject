package org.example.demo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatRequest {

    @NotBlank(message = "问题不能为空")
    // 500 字远大于正常提问，但能挡住「粘贴一整篇文章」把 prompt 撑爆
    @Size(max = 500, message = "问题不能超过 500 字")
    private String question;

    /**
     * 会话标识。首轮为空，后端生成后返回；后续追问回传该值以携带上下文。
     * 长度必须限制：库里 session_id 是 varchar(64)，超长会直接抛 SQL 异常变成 500。
     */
    @Size(max = 64, message = "会话标识过长")
    private String sessionId;

    /**
     * 检索模式，仅用于实验对比与现场演示：
     * vector 为纯向量检索，hybrid 为向量+关键词混合检索。
     * 留空时按 application.yml 中的 rag.hybrid.enabled 决定。
     */
    private String retrievalMode;

    /**
     * 元数据过滤：发布年份下界（含）。null 表示不限。
     * 上下界都必须限制在合理区间：yearTo+1 拼 SQL 开区间时 Integer.MAX_VALUE 会
     * 溢出成负数年份，999999 会变成非法日期字面量导致 ::date 转换异常。
     */
    @Min(value = 1990, message = "年份下限不早于 1990")
    @Max(value = 2100, message = "年份上限不晚于 2100")
    private Integer yearFrom;

    /**
     * 元数据过滤：发布年份上界（含）。null 表示不限
     */
    @Min(value = 1990, message = "年份下限不早于 1990")
    @Max(value = 2100, message = "年份上限不晚于 2100")
    private Integer yearTo;

    /**
     * 元数据过滤：资料来源（官网抓取/教务处/微信导入等）。null 表示不限
     */
    private String source;

    /**
     * 本轮的思考档位：{@code off} / {@code low} / {@code medium} / {@code high}。
     * <p>
     * 由前端「思考」开关传入，覆盖 {@code rag.model.think-level} 的默认值，只影响这一轮。
     * 留空表示沿用配置——脚本、旧版前端不传也不影响它们的行为。
     * <p>
     * 注意取值会做白名单校验（见 Controller），非法值当作没传：
     * 这个字段最终会进 Ollama 请求体，不能让它原样透传。
     */
    private String thinkLevel;

    /**
     * 要替换的历史记录 ID（重新生成 / 修改问题重问时传入）。
     * <p>
     * 语义是「新答案落库成功后再删掉这条旧记录」，不是先删后答——生成过程可能失败、
     * 用户可能中途停止，先删会让用户白白损失一条已有答案。
     * 只允许删自己的记录（按 user_id 过滤），传别人的 ID 不会生效。
     */
    private Long replaceHistoryId;
}