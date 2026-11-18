package org.example.demo.util;

/**
 * pgvector 字面量转换工具。
 * <p>
 * PostgreSQL 的 vector 类型没有对应的 JDBC 类型，统一以字符串 '[0.1,0.2,...]' 传入，
 * 在 SQL 里用 ::vector 强转。
 */
public final class PgVectors {

    private PgVectors() {
    }

    public static String toLiteral(float[] vector) {
        if (vector == null || vector.length == 0) {
            throw new IllegalArgumentException("向量不能为空");
        }
        StringBuilder builder = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(vector[i]);
        }
        return builder.append(']').toString();
    }
}
