package org.example.demo.service.impl;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.example.demo.service.ModelGateway;
import org.example.demo.vo.SourceVO;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 表格 NL2SQL：聚合类问题（多少、统计、平均、排名）不再让模型对着截断的上下文「点数」，
 * 而是从检索命中的文档里取结构化表格（document_tables），让模型生成 SQL 对全量行精确计算。
 * <p>
 * <b>安全模型（三层，缺一不可）：</b>
 * <ol>
 *   <li><b>数据库权限兜底</b>：执行模型 SQL 的连接用 rag_reader 账号，只被授予
 *       {@code document_tables} 的 SELECT。这是唯一在执行期强制生效的一层——
 *       前两层都是字符串/语法检查，理论上都可能被绕过。</li>
 *   <li><b>语句结构校验</b>：必须以 SELECT/with 开头、只允许一条、所有 FROM 后的表引用
 *       必须是 document_tables 或 jsonb_array_elements，禁止 JOIN/UNION/子查询跨表、
 *       禁止注释与双引号标识符、禁止 pg_* / lo_* 等系统函数。</li>
 *   <li><b>执行期约束</b>：连接 setReadOnly、语句级 5 秒超时、结果最多 30 行 8 列。</li>
 * </ol>
 * 任何一步失败都返回 null，问答主流程原样走 RAG 上下文——SQL 路径是增强，不是依赖。
 * <p>
 * 为什么在类内部自建连接池而不是注册成 {@code DataSource} Bean：Spring 里多一个
 * {@code DataSource} 候选会让 MyBatis 的 {@code @ConditionalOnSingleCandidate} 失效，
 * 整个持久层装配不上。这里改成私有连接池，用完随 Bean 销毁。
 */
@Slf4j
@Service
public class TableQueryService {

    /**
     * 聚合意图触发词。宽匹配是故意的：误触发只多一次 LLM 调用，漏触发则永远错过精确计算。
     */
    private static final Pattern AGGREGATE_INTENT = Pattern.compile(
            "多少|几个|几栋|几门|几项|几条|统计|数量|总数|总共|一共|平均|排名|排位|最多|最少|最高|最低|占比|比例|比对|汇总|列举出所有|都有哪些");

    /**
     * 每次最多给模型几张表的 schema。多了 SQL 生成质量下降，也偏离“命中哪篇查哪篇”的直觉。
     */
    private static final int MAX_TABLES = 3;

    /**
     * schema 里每张表给模型看的样例行数——够它理解列语义即可
     */
    private static final int SAMPLE_ROWS = 3;

    private static final int MAX_RESULT_ROWS = 30;
    private static final int MAX_RESULT_COLS = 8;
    private static final int SQL_TIMEOUT_SECONDS = 5;

    /**
     * 结果行的单元格长度上限：表格单元格偶有整段简介，注入 prompt 前截断
     */
    private static final int CELL_LIMIT = 60;

    /**
     * 禁止出现的关键字/模式。用正则而不是 contains：
     * {@code contains("do ")} 会被 "document " 误伤，也挡不住 "union" 这类词边界问题。
     */
    private static final Pattern[] FORBIDDEN_PATTERNS = {
            Pattern.compile("--"),
            Pattern.compile("/\\*"),
            Pattern.compile("\\b(insert|update|delete|drop|alter|create|grant|revoke|copy|truncate"
                    + "|vacuum|merge|call|execute|prepare|deallocate|analyze|comment|security|into)\\b"),
            Pattern.compile("\\b(pg_[a-z_]+|lo_[a-z_]+|dblink|current_setting|set_config|pg_sleep)\\b"),
            Pattern.compile("\\b(union|intersect|except)\\b"),
            Pattern.compile("\\bjoin\\b"),
            Pattern.compile("\""),
            Pattern.compile("\\$\\$"),
    };

    private static final Pattern FROM = Pattern.compile("\\bfrom\\b");

    /** FROM 之后的第一个标识符（表名或函数名，允许 schema.table 形式） */
    private static final Pattern TABLE_REF = Pattern.compile("^([a-z_][\\w.]*)");

    private final ModelGateway modelGateway;

    /** 主数据源：仅用于读取表元数据（固定 SQL，无注入面） */
    private final DataSource dataSource;

    /** 只读连接池：执行模型生成的 SQL，账号权限只有 document_tables SELECT */
    private final HikariDataSource readerDataSource;

    public TableQueryService(
            ModelGateway modelGateway,
            DataSource dataSource,
            @Value("${rag.table-query.reader-url:jdbc:postgresql://localhost:5432/student_rag}") String readerUrl,
            @Value("${rag.table-query.reader-username:rag_reader}") String readerUsername,
            @Value("${rag.table-query.reader-password:}") String readerPassword) {
        this.modelGateway = modelGateway;
        this.dataSource = dataSource;

        HikariConfig config = new HikariConfig();
        config.setPoolName("nl2sql-reader");
        config.setJdbcUrl(readerUrl);
        config.setUsername(readerUsername);
        config.setPassword(readerPassword);
        // NL2SQL 只在统计类问题触发，并发极低，两条连接足够
        config.setMaximumPoolSize(2);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(5000);
        // 连接级只读：与账号权限叠加，任何写操作都会失败
        config.setReadOnly(true);
        this.readerDataSource = new HikariDataSource(config);
    }

    @PreDestroy
    public void closeReaderPool() {
        if (readerDataSource != null) {
            readerDataSource.close();
        }
    }

    /**
     * 尝试对聚合类问题做 SQL 精确查询。
     *
     * @return 可注入生成上下文的结果块文本；不满足条件或任何一步失败返回 null
     */
    public String queryForContext(String question, List<SourceVO> sources) {
        try {
            if (!AGGREGATE_INTENT.matcher(question).find()) {
                return null;
            }
            Set<Long> docIds = new LinkedHashSet<>();
            for (SourceVO source : sources) {
                if (source.getDocumentId() != null) {
                    docIds.add(source.getDocumentId());
                }
            }
            if (docIds.isEmpty()) {
                return null;
            }

            List<TableMeta> tables = loadTables(docIds);
            if (tables.isEmpty()) {
                log.info("NL2SQL 跳过：命中文档无结构化表，文档：{}", docIds);
                return null;
            }

            String sql = generateSql(question, tables);
            if (sql == null) {
                return null;
            }
            QueryResult result = execute(sql);
            if (result == null || result.rows.isEmpty()) {
                log.info("NL2SQL 执行成功但无结果，回退 RAG 上下文。SQL: {}",
                        sql.replaceAll("\\s+", " "));
                return null;
            }
            log.info("NL2SQL 命中：表 {} 张，SQL 返回 {} 行", tables.size(), result.rows.size());
            return render(tables, result);
        } catch (Exception e) {
            // SQL 路径任何意外都不能影响正常问答
            log.warn("NL2SQL 失败，回退 RAG 上下文：{}", e.getMessage());
            return null;
        }
    }

    private record TableMeta(long id, String filename, String sheetName, List<String> columns,
                             int rowCount, List<List<String>> samples) {
    }

    private record QueryResult(List<String> header, List<List<String>> rows) {
    }

    /**
     * 候选文档的结构化表，行数多的优先——聚合问题通常问的是大表。
     * <p>
     * 这条 SQL 是拼在代码里的固定语句，docIds 也全是 Long，没有注入面，
     * 所以走主数据源；只有下面「执行模型 SQL」那一步才必须用只读连接。
     */
    private List<TableMeta> loadTables(Set<Long> docIds) {
        String in = docIds.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
        List<TableMeta> tables = new ArrayList<>();
        String sql = """
                SELECT t.id, d.filename, t.sheet_name, t.columns, t.row_count, t.rows
                FROM document_tables t
                JOIN documents d ON d.id = t.document_id AND d.deleted = 0 AND d.status = 1
                WHERE t.document_id IN (%s)
                ORDER BY t.row_count DESC
                LIMIT %d""".formatted(in, MAX_TABLES);
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                List<List<String>> allRows = parseRows(rs.getString("rows"));
                List<List<String>> samples = new ArrayList<>();
                for (int i = 0; i < allRows.size() && samples.size() < SAMPLE_ROWS; i++) {
                    samples.add(allRows.get(i));
                }
                tables.add(new TableMeta(
                        rs.getLong("id"),
                        rs.getString("filename"),
                        rs.getString("sheet_name"),
                        parseRows(rs.getString("columns")).stream().findFirst().orElse(List.of()),
                        rs.getInt("row_count"),
                        samples));
            }
        } catch (Exception e) {
            log.warn("读取结构化表失败：{}", e.getMessage());
            return List.of();
        }
        return tables;
    }

    /**
     * jsonb 列文本 → 二维字符串数组。存进去时是 [["a","b"],...]，手动解析避免引入额外依赖。
     */
    private List<List<String>> parseRows(String json) {
        List<List<String>> rows = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return rows;
        }
        Matcher array = Pattern.compile("\\[(.*?)\\]").matcher(json);
        while (array.find()) {
            List<String> cells = new ArrayList<>();
            Matcher cell = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(array.group(1));
            while (cell.find()) {
                // 反转义 JSON 字符串里最常见的两种转义
                cells.add(cell.group(1).replace("\\\"", "\"").replace("\\\\", "\\"));
            }
            rows.add(cells);
        }
        return rows;
    }

    /**
     * 让当前对话模型生成一条只读 SQL。jsonb 行取列的固定写法在 prompt 里给了范式，
     * 模型照着写命中率远高于自由发挥。
     */
    private String generateSql(String question, List<TableMeta> tables) {
        StringBuilder schema = new StringBuilder();
        for (TableMeta table : tables) {
            schema.append("表 id=").append(table.id())
                    .append("（文档：").append(table.filename())
                    .append("，表格：").append(table.sheetName())
                    .append("，共 ").append(table.rowCount()).append(" 行数据）\n")
                    .append("  列: ").append(table.columns()).append('\n')
                    .append("  样例行:\n");
            for (List<String> row : table.samples()) {
                schema.append("    ").append(row).append('\n');
            }
        }

        String prompt = """
                你是 SQL 生成器。根据问题和表结构，写一条 PostgreSQL 查询语句。

                数据只有一张物理表 document_tables，结构固定：
                - id：表编号（下面给出了候选表的 id）
                - rows：jsonb 二维数组，第 1 个元素对应第 1 列
                - row_count：数据行数

                取列的固定写法：r->>0 表示第 1 列，r->>1 表示第 2 列，以此类推。
                注意：下标必须是整数字面量（r->>0），禁止写成 r->>'0'——文本键对 jsonb 数组
                是对象键查找，永远返回 NULL。展开行的固定写法：jsonb_array_elements(rows) AS r

                候选表：
                %s
                用户问题：%s

                要求：
                1. 只生成一条查询语句（SELECT 或 WITH ... SELECT），只允许查 document_tables，禁止任何写操作
                2. 计数用 COUNT(*)，去重计数用 COUNT(DISTINCT ...)，求和用 SUM((...)::numeric)
                3. 数值列做 SUM/AVG 前必须转 ::numeric；单元格值可能带空格，比较时用 trim()
                4. 名称/分类列的值常与问法不完全一致（如问「人工智能」实际值是「人工智能创意设计微专业」），
                   一律用 ILIKE '%%关键词%%' 模糊匹配，不要用 = 精确比较
                5. 合并单元格展开后同名只出现在首行，需要时可按行序向前填充（窗口函数 max(...) over (...)）
                6. 聚合查询不需要 LIMIT；列清单查询加 LIMIT 50
                7. 只输出 SQL 本身，不要解释，不要 markdown 代码块标记
                8. 展开数组只用逗号写法：FROM document_tables, jsonb_array_elements(rows) AS r
                   不要写 JOIN、LATERAL、UNION 或子查询——这些会被安全校验拒绝
                """.formatted(schema, question);

        try {
            String output = modelGateway.call(new Prompt(prompt), "NL2SQL");
            if (output == null || output.isBlank()) {
                log.warn("NL2SQL 生成返回空（prompt {} 字）", prompt.length());
                return null;
            }
            // 剥掉模型自作主张加的 markdown 围栏
            Matcher fence = Pattern.compile("```(?:sql)?\\s*(.*?)```", Pattern.DOTALL).matcher(output);
            String candidate = fence.find() ? fence.group(1) : output;
            return validate(candidate.trim());
        } catch (Exception e) {
            log.warn("NL2SQL 生成失败：{}", e.getMessage());
            return null;
        }
    }

    /**
     * 语句结构校验。
     * <p>
     * 与旧版的区别：旧版只检查「整条 SQL 里出现过 document_tables 这个子串」，
     * 于是 {@code select 'document_tables' as t, username, password from users}
     * 能全部通过。现在检查的是<b>每一个 FROM 后面的表引用</b>是否在白名单内。
     */
    private String validate(String sql) {
        if (sql == null || sql.isBlank()) {
            return null;
        }
        String trimmed = sql.trim();
        String oneLine = trimmed.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);

        // 只允许结尾一个分号，去掉后若仍含分号即为多语句
        if (oneLine.endsWith(";")) {
            oneLine = oneLine.substring(0, oneLine.length() - 1).trim();
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }

        if (!(oneLine.startsWith("select ") || oneLine.startsWith("with "))) {
            reject("非 SELECT/CTE", oneLine);
            return null;
        }
        if (oneLine.contains(";")) {
            reject("多语句", oneLine);
            return null;
        }
        for (Pattern pattern : FORBIDDEN_PATTERNS) {
            if (pattern.matcher(oneLine).find()) {
                reject("命中禁止模式 " + pattern.pattern(), oneLine);
                return null;
            }
        }
        if (!onlyDocumentTables(oneLine)) {
            reject("FROM 子句出现白名单外的表", oneLine);
            return null;
        }
        return trimmed;
    }

    /**
     * 遍历所有 FROM（包括子查询/CTE 里的），每个表引用都必须在白名单内。
     * <p>
     * 只检查第一个 FROM 是不够的：{@code where id in (select id from users)}
     * 的第一个 FROM 是 document_tables，第二个才是真正泄露数据的那个。
     */
    private boolean onlyDocumentTables(String oneLine) {
        Matcher matcher = FROM.matcher(oneLine);
        boolean sawFrom = false;
        while (matcher.find()) {
            sawFrom = true;
            String tail = oneLine.substring(matcher.end()).trim();
            String table = firstIdentifier(tail);

            // LATERAL 只是修饰符，真正的来源是它后面的函数
            if ("lateral".equals(table)) {
                tail = tail.substring(tail.indexOf("lateral") + "lateral".length()).trim();
                table = firstIdentifier(tail);
            }

            if (table == null) {
                return false;
            }
            if (!"document_tables".equals(table) && !table.startsWith("jsonb_array_elements")) {
                return false;
            }
        }
        return sawFrom;
    }

    private String firstIdentifier(String text) {
        Matcher matcher = TABLE_REF.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private void reject(String reason, String sql) {
        log.warn("NL2SQL 拒绝执行（{}）：{}", reason, sql);
    }

    /**
     * 只读连接 + 语句级超时执行，结果截断。
     */
    private QueryResult execute(String sql) {
        try (Connection conn = readerDataSource.getConnection()) {
            // 双保险：池配置已设 readOnly，这里再显式设一次，避免池实现差异
            conn.setReadOnly(true);
            try (Statement st = conn.createStatement()) {
                st.setQueryTimeout(SQL_TIMEOUT_SECONDS);
                // 驱动层的 queryTimeout 之外再加数据库侧兜底：
                // 某些情况下 socket 超时不会真正取消服务端查询
                st.execute("SET statement_timeout = " + (SQL_TIMEOUT_SECONDS * 1000));
                try (ResultSet rs = st.executeQuery(sql)) {
                    int colCount = Math.min(rs.getMetaData().getColumnCount(), MAX_RESULT_COLS);
                    List<String> header = new ArrayList<>();
                    for (int c = 1; c <= colCount; c++) {
                        header.add(rs.getMetaData().getColumnLabel(c));
                    }
                    List<List<String>> rows = new ArrayList<>();
                    while (rs.next() && rows.size() < MAX_RESULT_ROWS) {
                        List<String> row = new ArrayList<>();
                        for (int c = 1; c <= colCount; c++) {
                            String value = rs.getString(c);
                            row.add(value == null ? "" : truncate(value, CELL_LIMIT));
                        }
                        rows.add(row);
                    }
                    return new QueryResult(header, rows);
                }
            }
        } catch (Exception e) {
            log.warn("NL2SQL 执行失败：{}，SQL: {}", e.getMessage(), sql.replaceAll("\\s+", " "));
            return null;
        }
    }

    private String truncate(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit) + "…";
    }

    /**
     * 渲染成注入生成上下文的结果块。
     */
    private String render(List<TableMeta> tables, QueryResult result) {
        StringBuilder sb = new StringBuilder("【结构化数据查询结果】（来自知识库表格 ");
        sb.append(tables.get(0).filename()).append(" 等 ").append(tables.size())
                .append(" 张表，以下数字由 SQL 对全量数据精确计算，数量、统计类结论以此为准）\n");
        StringBuilder headerLine = new StringBuilder();
        for (String h : result.header()) {
            headerLine.append(h).append(" | ");
        }
        sb.append(headerLine).append('\n');
        for (List<String> row : result.rows()) {
            for (String cell : row) {
                sb.append(cell).append(" | ");
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
