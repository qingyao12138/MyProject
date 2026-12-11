package org.example.demo.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 领域同义词扩展（实体解析）。
 * <p>
 * 解决的是「用户问法和文档用词不一致」导致的漏召回：学生说「饭卡丢了怎么补」，
 * 文档里写的是「校园一卡通挂失补办」，两边只有个别字重合，向量也可能因为句式差异而偏低。
 * 做法是把一组指代同一事物的说法视为等价，召回时用整组词去匹配。
 * <p>
 * 只扩展「实体别名」，不扩展上下位概念（如「考试→期末考试/补考」）：
 * 后者会把大量无关块拉进候选池，而关键词通道是按命中词数排序的，噪音会直接挤掉正确结果。
 * <p>
 * 扩展词只参与召回，不参与覆盖率打分——否则问「一卡通」，文档里只出现「校园卡」就会被算成漏词，
 * 反而压低得分。
 */
public final class TermExpansion {

    /**
     * 同义词组。组内任一词命中，其余词作为等价说法加入召回。
     */
    private static final List<List<String>> GROUPS = List.of(
            List.of("一卡通", "校园卡", "饭卡", "学生卡", "校园一卡通", "ic卡"),
            List.of("教务处", "教务办", "教务", "教学办", "教务科"),
            List.of("学工处", "学生处", "学生工作部", "学工部", "学生工作处"),
            List.of("医保", "医疗保险", "医保报销", "门诊报销", "公费医疗"),
            List.of("校园网", "无线网", "wifi", "校园wifi", "上网认证"),
            List.of("宿舍", "寝室", "公寓", "学生公寓"),
            List.of("保研", "推免", "推荐免试"),
            List.of("四六级", "英语四六级", "cet", "cet4", "cet6", "大学英语四级", "大学英语六级"),
            List.of("勤工助学", "勤工俭学"),
            List.of("助学贷款", "生源地贷款", "国家助学贷款", "生源地信用助学贷款"),
            List.of("转专业", "专业分流", "转专业申请"),
            List.of("校医院", "医务室", "卫生所"),
            List.of("图书馆", "馆藏", "借阅", "图书借阅"),
            List.of("成绩单", "成绩证明", "学籍证明"),
            List.of("就业中心", "就业指导中心", "招就处", "招生就业处"),
            List.of("保卫处", "保卫部", "安保处")
    );

    private static final int MAX_EXTRA = 6;

    private TermExpansion() {
    }

    /**
     * 为每个查询词补上它的等价说法。
     *
     * @param terms    分词结果，原样保留在最前面，顺序不变
     * @param maxExtra 最多补充多少个词，防止短问题被扩成一大串
     * @return 原词 + 等价词，已去重
     */
    public static List<String> expand(List<String> terms, int maxExtra) {
        if (terms == null || terms.isEmpty()) {
            return List.of();
        }
        int budget = maxExtra <= 0 ? MAX_EXTRA : maxExtra;
        Set<String> expanded = new LinkedHashSet<>(terms);
        List<String> added = new ArrayList<>();

        for (String term : terms) {
            for (List<String> group : GROUPS) {
                if (!group.contains(term)) {
                    continue;
                }
                for (String alias : group) {
                    if (added.size() >= budget) {
                        return withAll(terms, added);
                    }
                    if (expanded.add(alias)) {
                        added.add(alias);
                    }
                }
            }
        }
        return withAll(terms, added);
    }

    private static List<String> withAll(List<String> terms, List<String> added) {
        List<String> result = new ArrayList<>(terms);
        result.addAll(added);
        return result;
    }

    /**
     * 供调试与文档使用：查看某个词属于哪一组
     */
    public static List<String> groupOf(String term) {
        return GROUPS.stream()
                .filter(group -> group.contains(term))
                .findFirst()
                .orElse(List.of());
    }

    /**
     * 组的只读视图，便于测试用例遍历
     */
    public static Map<String, List<String>> dictionary() {
        return GROUPS.stream().collect(java.util.stream.Collectors.toMap(
                group -> group.get(0), group -> group, (a, b) -> a, java.util.LinkedHashMap::new));
    }
}
