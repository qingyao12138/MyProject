package org.example.demo.util;

import lombok.extern.slf4j.Slf4j;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NL2SQL 的语句安全校验。
 * <p>
 * 抽成独立的静态工具类有两个原因：
 * <ol>
 *   <li><b>可测</b>：这是全系统最该被攻击用例覆盖的一段代码，不能埋在 Service 的私有方法里；</li>
 *   <li><b>单一职责</b>：SQL 生成与安全校验是两件事，分开后 TableQueryService 只管流程编排。</li>
 * </ol>
 * <p>
 * <b>它不是唯一防线</b>：真正的兜底是数据库权限（rag_reader 只被授予 document_tables 的 SELECT）。
 * 这里做的是「尽量不让明显越界的语句走到数据库」，以及把攻击意图记进日志。
 */
@Slf4j
public final class SqlSafetyValidator {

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

    /** FROM 子句的结束位置：遇到这些关键字说明表引用列举完了 */
    private static final Pattern FROM_END = Pattern.compile(
            "\\b(where|group|order|limit|having|offset|fetch|for|window)\\b");

    /** FROM 之后的第一个标识符（表名或函数名，允许 schema.table 形式） */
    private static final Pattern TABLE_REF = Pattern.compile("^([a-z_][\\w.]*)");

    /** CTE 定义：with x as (...) / , y as (...) */
    private static final Pattern CTE_DEF = Pattern.compile("(?:with|,)\\s+([a-z_]\\w*)\\s+as\\s*\\(");

    private static final int MAX_SQL_LENGTH = 4000;

    private SqlSafetyValidator() {
    }

    /**
     * 校验并返回可执行的 SQL；不合法返回 null。
     * <p>
     * 合法的定义：单条 SELECT / WITH...SELECT；所有 FROM 后的表引用都在白名单内
     * （document_tables_public、jsonb_array_elements、lateral）；不含写操作、系统函数、
     * 注释、双引号标识符与多语句。
     */
    public static String validate(String sql) {
        if (sql == null || sql.isBlank()) {
            return null;
        }
        String trimmed = sql.trim();
        if (trimmed.length() > MAX_SQL_LENGTH) {
            reject("SQL 过长", trimmed);
            return null;
        }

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
     * 遍历所有 FROM（包括子查询/CTE 里的），把每个 FROM 子句按逗号拆开，逐段校验表引用。
     * <p>
     * 两个必须处理的情况：
     * <ul>
     *   <li><b>逗号拼接</b>：{@code from document_tables, users} 里 users 前面没有 FROM 关键字，
     *       只看「FROM 后第一个标识符」会整条放过；</li>
     *   <li><b>CTE</b>：{@code with x as (...) select ... from x} 的第二个 FROM 是 CTE 名，
     *       不是物理表，必须放行，否则合法的聚合查询会被误杀。</li>
     * </ul>
     * 子查询里的 FROM 会被独立匹配到，所以 {@code where id in (select id from users)}
     * 仍然逃不掉。
     */
    private static boolean onlyDocumentTables(String oneLine) {
        Set<String> ctes = cteNames(oneLine);
        Matcher matcher = FROM.matcher(oneLine);
        boolean sawFrom = false;

        while (matcher.find()) {
            sawFrom = true;
            int start = matcher.end();
            Matcher endMatcher = FROM_END.matcher(oneLine);
            endMatcher.region(start, oneLine.length());
            int stop = endMatcher.find() ? endMatcher.start() : oneLine.length();

            String clause = oneLine.substring(start, stop);
            // 按逗号拆：每段都必须是一个允许的来源
            for (String part : clause.split(",")) {
                String segment = part.trim();
                // LATERAL 只是修饰符，真正的来源是它后面的函数
                if (segment.startsWith("lateral ")) {
                    segment = segment.substring("lateral ".length()).trim();
                }
                String table = firstIdentifier(segment);
                if (table == null || !allowedSource(table, ctes)) {
                    return false;
                }
            }
        }
        return sawFrom;
    }

    private static Set<String> cteNames(String oneLine) {
        Set<String> names = new HashSet<>();
        if (!oneLine.startsWith("with ")) {
            return names;
        }
        Matcher matcher = CTE_DEF.matcher(oneLine);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    private static boolean allowedSource(String table, Set<String> ctes) {
        // 白名单是 document_tables_public（只含已审核文档的视图），不是底层表：
        // 待审核/已驳回文档的表格在 SQL 路径上同样不可见，审批流两条路径一致
        return "document_tables_public".equals(table)
                || table.startsWith("jsonb_array_elements")
                || ctes.contains(table);
    }

    private static String firstIdentifier(String text) {
        Matcher matcher = TABLE_REF.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static void reject(String reason, String sql) {
        log.warn("NL2SQL 拒绝执行（{}）：{}", reason, sql);
    }
}
