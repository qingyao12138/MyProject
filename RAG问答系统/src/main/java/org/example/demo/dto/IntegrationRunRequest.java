package org.example.demo.dto;

/**
 * 接入时提交的源库连接参数，字段与导出器的 ConnectionSpec 一一对应。
 * <p>
 * 为什么不在 RAG 里保存这些参数：密码不落库是既定原则（知识库上传也从不存密码），
 * 每次接入由管理员现填，后端只把它转发给本机导出器，用完即弃。
 */
public record IntegrationRunRequest(
        String type,
        String url,
        String host,
        Integer port,
        String database,
        String username,
        String password,
        String schema) {

    public void validate() {
        boolean custom = url != null && !url.isBlank();
        if (custom && !url.trim().startsWith("jdbc:")) {
            throw new IllegalArgumentException("自定义 URL 需要以 jdbc: 开头");
        }
        if (!custom && (type == null || type.isBlank())) {
            throw new IllegalArgumentException("请选择数据库类型");
        }
        if (!custom && (database == null || database.isBlank())) {
            throw new IllegalArgumentException("请填写数据库名，或提供自定义 JDBC URL");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("请填写数据库用户名");
        }
    }
}
