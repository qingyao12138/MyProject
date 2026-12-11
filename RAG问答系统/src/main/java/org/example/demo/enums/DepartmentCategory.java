package org.example.demo.enums;

import java.util.Arrays;
import java.util.List;

/**
 * 部门的机构分类，取值与学校官网「机构设置」的栏目一一对应
 * （https://www.xync.edu.cn/jgsz/）。
 *
 * <p>为什么要分类：部门在校内是几十个的量级，平铺成一个下拉学生找不到；
 * 官网本身就是按党群 / 行政 / 教学 / 教辅 / 附属 / 校办企业组织的，
 * 下拉照这个分组，符合师生的查找习惯。
 *
 * <p>{@code code} 存数据库（稳定标识，重命名中文名不影响历史数据），
 * {@code label} 只用于展示。
 */
public enum DepartmentCategory {

    /** 党群机构：党政办公室、党委各部、工会、团委、纪委 */
    PARTY("党群机构", 1),

    /** 行政机构：教务处、人事处、各职能处室 */
    ADMIN("行政机构", 2),

    /** 教学机构：各二级学院、书院、培训与继续教育 */
    TEACHING("教学机构", 3),

    /** 教辅机构：图书馆、档案馆、实验室管理处 */
    SUPPORT("教辅机构", 4),

    /** 附属机构：附属中小学、基础教育集团 */
    AFFILIATED("附属机构", 5),

    /**
     * 校办企业：官网有此栏目但当前为空。
     * 保留枚举值，企业挂牌后建部门即可直接用，不必再改代码和迁移。
     */
    ENTERPRISE("校办企业", 6);

    private final String label;

    /** 展示顺序。枚举声明顺序也可以，但显式给出数字便于前端按值排序时不受声明顺序影响 */
    private final int sort;

    DepartmentCategory(String label, int sort) {
        this.label = label;
        this.sort = sort;
    }

    public String getLabel() {
        return label;
    }

    public int getSort() {
        return sort;
    }

    /** 按声明顺序（即官网栏目顺序）返回全部分类，供前端展示分组标题 */
    public static List<DepartmentCategory> ordered() {
        return Arrays.stream(values())
                .sorted((a, b) -> Integer.compare(a.sort, b.sort))
                .toList();
    }

    /**
     * 校验并归一化前端传来的分类码。
     *
     * <p>大小写不敏感、去空白：前端下拉传的是大写枚举名，但手工调接口时
     * 写 {@code teaching} 也不该被拒。空值返回 null，由调用方决定是报错还是取默认值。
     *
     * @throws IllegalArgumentException 传了不在枚举里的值
     */
    public static DepartmentCategory of(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim().toUpperCase();
        for (DepartmentCategory category : values()) {
            if (category.name().equals(normalized)) {
                return category;
            }
        }
        throw new IllegalArgumentException("未知的部门分类：" + code
                + "，可选值：" + String.join(" / ", Arrays.stream(values()).map(Enum::name).toList()));
    }

    /** 分类码 → 中文名；查不到时原样返回，避免历史脏数据导致展示空白 */
    public static String labelOf(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        for (DepartmentCategory category : values()) {
            if (category.name().equalsIgnoreCase(code.trim())) {
                return category.label;
            }
        }
        return code;
    }
}
