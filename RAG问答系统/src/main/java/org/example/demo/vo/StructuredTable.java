package org.example.demo.vo;

import java.util.List;

/**
 * 一张结构化表格：Excel 的一个 sheet / PDF 抽出的一个表格区。
 * <p>
 * 行列语义完整保留（Markdown 切块只是给检索用的投影），聚合类问题
 * （多少、统计、平均）从这里走 SQL 精确计算，不靠模型点数。
 *
 * @param sheetName Excel 的 sheet 名 / PDF 的「第N页表格M」
 * @param columns   表头，如 [课程, 参考人数, 考试时间, 考场]
 * @param rows      数据行，每行与 columns 等长
 */
public record StructuredTable(String sheetName, List<String> columns, List<List<String>> rows) {

    public int rowCount() {
        return rows == null ? 0 : rows.size();
    }
}
