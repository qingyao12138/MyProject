package org.example.demo.util;

import java.util.regex.Pattern;

/**
 * 从入库文件名还原「页面标题」。
 * <p>
 * 入库时文件名是「栏目/机构_页面标题_后缀」的形式，后缀有两种：抓取脚本拼的文章 id
 * （{@code _25681}）与导入脚本拼的去重哈希（{@code _6eda071d}），都不属于标题。
 * <p>
 * 之所以单独抽一个类：标题在检索链路上有三处用途——标题通道的关键词匹配、
 * 分块标题覆盖率打分、交叉编码重排的输入前缀。三处必须用同一套还原规则，
 * 否则会出现「召回说标题命中、重排看到的却是另一个标题」的自相矛盾。
 */
public final class DocumentTitle {

    /**
     * 可剥离的扩展名，按长度从长到短匹配（{@code .htm.txt} 要先于 {@code .txt} 剥掉）
     */
    private static final String[] SUFFIXES = {
            ".htm.txt", ".html.txt", ".txt", ".docx", ".doc", ".pdf", ".xlsx", ".xls", ".md"
    };

    /**
     * 尾部去重哈希，导入脚本用 8 位十六进制，这里放宽到 6~32 位
     */
    private static final Pattern HASH_SUFFIX = Pattern.compile("_[0-9a-f]{6,32}$", Pattern.CASE_INSENSITIVE);

    /**
     * 尾部文章 id
     */
    private static final Pattern ID_SUFFIX = Pattern.compile("_\\d{3,8}$");

    private DocumentTitle() {
    }

    /**
     * @param filename 入库文件名，可为 null
     * @return 可读标题；入参为空时返回空串
     */
    public static String of(String filename) {
        if (filename == null || filename.isBlank()) {
            return "";
        }
        String text = filename.trim();
        for (String suffix : SUFFIXES) {
            if (text.toLowerCase().endsWith(suffix)) {
                text = text.substring(0, text.length() - suffix.length());
                break;
            }
        }
        text = HASH_SUFFIX.matcher(text).replaceFirst("");
        text = ID_SUFFIX.matcher(text).replaceFirst("");
        // 下划线是「机构_标题」的分隔符，换成空格后 jieba 才切得开，
        // 否则「马克思主义学院_城市管理专业介绍」会被当成一个整体词
        return text.replace('_', ' ').trim();
    }
}
