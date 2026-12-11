package org.example.demo.service;

import org.example.demo.vo.StructuredTable;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface DocumentParseService {

    /**
     * 解析文档：产出检索用的分块，以及（Excel/PDF 表格类文档才有的）结构化表格。
     * <p>
     * 结构化表格是 NL2SQL 的数据源——切块里的 Markdown 表是给向量/关键词检索的投影，
     * 行列聚合计算必须回到这里。纯文本类文档 tables 为空。
     */
    ParseResult parseDocument(MultipartFile file);

    /**
     * 纯文本切分（部门答疑回答入库用）：与文档解析共用同一套「结构优先」规则，
     * 保证问答沉淀出来的分块和普通文档分块在检索侧无差别。
     *
     * @param text  待切分文本
     * @param title 块头前缀（可为空）
     */
    List<String> splitText(String text, String title);

    /**
     * @param chunks 检索用分块
     * @param tables 结构化表格，无表格文档为空列表
     */
    record ParseResult(List<String> chunks, List<StructuredTable> tables) {

        public static ParseResult of(List<String> chunks) {
            return new ParseResult(chunks, List.of());
        }
    }
}
