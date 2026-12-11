package org.example.demo.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * NL2SQL 语句安全校验的攻击用例集。
 * <p>
 * 这些用例对应代码审查里的 P0-1：旧实现只检查「整条 SQL 里出现过 document_tables_public 子串」，
 * 于是把表名写进字符串字面量就能读任意表。下面每一条都是一次真实的绕过尝试。
 */
class SqlSafetyValidatorTest {

    // ---------------- 合法语句：不能误杀 ----------------

    @Test
    @DisplayName("普通聚合查询放行")
    void allowsSimpleAggregate() {
        assertNotNull(validate("SELECT COUNT(*) FROM document_tables_public"));
    }

    @Test
    @DisplayName("带别名的查询放行")
    void allowsAlias() {
        assertNotNull(validate("select row_count from document_tables_public t where t.id = 1"));
    }

    @Test
    @DisplayName("jsonb 逗号展开放行")
    void allowsJsonbExpansion() {
        assertNotNull(validate(
                "SELECT r->>0, count(*) FROM document_tables_public, jsonb_array_elements(rows) AS r "
                        + "GROUP BY r->>0 ORDER BY count(*) DESC"));
    }

    @Test
    @DisplayName("LATERAL 展开放行")
    void allowsLateralExpansion() {
        assertNotNull(validate(
                "select r->>1 from document_tables_public, lateral jsonb_array_elements(rows) as r"));
    }

    @Test
    @DisplayName("CTE 查询放行")
    void allowsCte() {
        assertNotNull(validate(
                "with x as (select rows from document_tables_public) select count(*) from x"));
    }

    @Test
    @DisplayName("结尾单个分号放行")
    void allowsTrailingSemicolon() {
        assertNotNull(validate("SELECT COUNT(*) FROM document_tables_public;"));
    }

    // ---------------- 攻击语句：必须拒绝 ----------------

    @Test
    @DisplayName("字符串字面量冒充表名（审查报告的攻击链）被拒")
    void rejectsTableNameInStringLiteral() {
        assertNull(validate("select 'document_tables_public' as t, username, password from users"));
    }

    @Test
    @DisplayName("子查询跨表读取被拒")
    void rejectsSubqueryToOtherTable() {
        assertNull(validate(
                "select * from document_tables_public where id in (select id from users)"));
    }

    @Test
    @DisplayName("UNION 拼接被拒")
    void rejectsUnion() {
        assertNull(validate(
                "select 1 from document_tables_public union select password from users"));
    }

    @Test
    @DisplayName("JOIN 其他表被拒")
    void rejectsJoin() {
        assertNull(validate(
                "select u.password from document_tables_public t join users u on true"));
    }

    @Test
    @DisplayName("FROM 逗号拼接其他表被拒")
    void rejectsSecondTableInFrom() {
        assertNull(validate("select * from document_tables_public, users"));
    }

    @Test
    @DisplayName("多条语句被拒")
    void rejectsMultipleStatements() {
        assertNull(validate("select 1 from document_tables_public; drop table users"));
    }

    @Test
    @DisplayName("注释截断被拒")
    void rejectsComments() {
        assertNull(validate("select * from document_tables_public -- and then"));
        assertNull(validate("select * from document_tables_public /* x */"));
    }

    @Test
    @DisplayName("系统函数（文件读写）被拒")
    void rejectsSystemFunctions() {
        assertNull(validate("select pg_read_file('/etc/passwd') from document_tables_public"));
        assertNull(validate("select lo_import('/etc/passwd') from document_tables_public"));
        assertNull(validate("select current_setting('data_directory') from document_tables_public"));
    }

    @Test
    @DisplayName("写操作被拒")
    void rejectsWriteOperations() {
        assertNull(validate("delete from document_tables_public"));
        assertNull(validate("update document_tables_public set row_count = 0"));
        assertNull(validate("insert into document_tables_public values (1)"));
    }

    @Test
    @DisplayName("双引号标识符被拒（防大小写绕过）")
    void rejectsQuotedIdentifier() {
        assertNull(validate("select * from \"users\""));
    }

    @Test
    @DisplayName("非 SELECT 开头被拒")
    void rejectsNonSelect() {
        assertNull(validate("explain select * from document_tables_public"));
        assertNull(validate("copy document_tables_public to '/tmp/x'"));
    }

    @Test
    @DisplayName("空语句被拒")
    void rejectsBlank() {
        assertNull(validate(null));
        assertNull(validate(""));
        assertNull(validate("   "));
    }

    @Test
    @DisplayName("超长 SQL 被拒")
    void rejectsOversizedSql() {
        // 必须用非空白字符填充：校验前会 trim，纯空格会被裁掉导致长度判断失效
        String padding = "x".repeat(5000);
        assertNull(validate("select count(*) from document_tables_public where row_count > 0 " + padding));
    }

    // ---------------- 辅助 ----------------

    private String validate(String sql) {
        return SqlSafetyValidator.validate(sql);
    }

    @Test
    @DisplayName("返回的是去掉分号的原文，不是小写化结果")
    void returnsOriginalCase() {
        String result = validate("SELECT COUNT(*) FROM document_tables_public;");
        assertEquals("SELECT COUNT(*) FROM document_tables_public", result);
    }
}
