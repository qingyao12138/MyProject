package org.example.demo.vo;

import lombok.Data;

/**
 * 检索元数据过滤器：把「只要某年的文件」「只要教务处发的」这类约束下推进召回 SQL。
 * <p>
 * 三个条件都是可选的，全部为空时等于不过滤（默认行为，检索走原路径）。
 * 过滤发生在 documents JOIN 层——documents 本来就在三路召回 SQL 里，
 * 加几个 WHERE 条件的代价远低于先召回后过滤再补召回。
 * <p>
 * 注意覆盖率：published_at 只在官网抓取时从网页元信息解析出来，全库约 16% 的文档有值。
 * 年份过滤会把未标注发布时间的文档一并排除，前端要如实提示这一点。
 */
@Data
public class RetrievalFilter {

    /**
     * 发布年份下界（含），对应 published_at >= yearFrom-01-01
     */
    private Integer yearFrom;

    /**
     * 发布年份上界（含），对应 published_at < yearTo+1-01-01
     */
    private Integer yearTo;

    /**
     * 资料来源：官网抓取 / 官网补抓 / 教务处 / 微信导入 / 学院官网 / 权威站点
     */
    private String source;

    /**
     * 是否处于空过滤状态——空过滤时检索走零开销的原路径
     */
    public boolean isEmpty() {
        return yearFrom == null && yearTo == null && (source == null || source.isBlank());
    }

    /**
     * 进缓存 key 用的指纹：过滤条件不同，同名查询不能共用缓存
     */
    public String cacheKey() {
        if (isEmpty()) {
            return "";
        }
        return "|f" + (yearFrom == null ? "" : yearFrom)
                + "-" + (yearTo == null ? "" : yearTo)
                + "-" + (source == null ? "" : source);
    }

    /**
     * SQL 里的日期下界字面量；yearFrom 为空时返回 null（SQL 侧跳过该条件）
     */
    public String sqlFrom() {
        return yearFrom == null ? null : yearFrom + "-01-01";
    }

    /**
     * SQL 里的日期上界（开区间）；yearTo 为空时返回 null
     */
    public String sqlTo() {
        return yearTo == null ? null : (yearTo + 1) + "-01-01";
    }

    /**
     * 一句话描述过滤条件，用于日志与「命中 0 条」时的用户提示
     */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        if (yearFrom != null && yearTo != null && yearFrom.equals(yearTo)) {
            sb.append(yearFrom).append("年");
        } else {
            if (yearFrom != null) {
                sb.append(yearFrom).append("年起");
            }
            if (yearTo != null) {
                sb.append(yearTo).append("年止");
            }
        }
        if (source != null && !source.isBlank()) {
            sb.append(sb.isEmpty() ? "" : "、").append(source).append("来源");
        }
        return sb.toString();
    }
}
