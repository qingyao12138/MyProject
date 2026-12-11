package org.example.demo.config;

import org.springframework.http.HttpMethod;

import java.util.List;

/**
 * 接口级鉴权规则表。
 * <p>
 * 为什么单独抽出来：规则原来直接写在 {@code SecurityConfig} 的链式调用里，
 * 人和测试都没法"读"它。抽成数据后有两个好处：
 * <ol>
 *   <li>{@code SecurityConfig} 只负责按顺序消费这张表，顺序即优先级；</li>
 *   <li>{@code ApiSecurityCoverageTest} 能拿它和所有 {@code @RestController} 的映射比对，
 *       新增接口忘了写规则时，测试直接失败——而不是悄悄退化成"登录即可访问"。</li>
 * </ol>
 * <p>
 * **顺序很重要**：Spring Security 按声明顺序匹配，具体路径必须写在通配规则之前，
 * 否则「删除文档」会落到「查看知识库」那条规则上。
 * <p>
 * 表里没有出现的路径，最终会落到 {@code anyRequest().authenticated()}（登录即可）。
 * 这是有意保留的兜底，但**不应该有业务接口依赖它**——依赖它的接口等于没有鉴权。
 */
public final class ApiSecurityRules {

    private ApiSecurityRules() {
    }

    /**
     * @param method       HTTP 方法；null 表示不限方法
     * @param authorities  需要的权限码；空数组表示"登录即可"（该接口有意对全体登录用户开放）
     * @param patterns     路径模式，支持 Ant 风格
     */
    public record Rule(HttpMethod method, String[] authorities, String[] patterns) {

        /** 任意方法 + 单个权限 */
        public static Rule of(String authority, String... patterns) {
            return new Rule(null, new String[]{authority}, patterns);
        }

        /** 指定方法 + 单个权限 */
        public static Rule of(HttpMethod method, String authority, String... patterns) {
            return new Rule(method, new String[]{authority}, patterns);
        }

        /** 指定方法 + 多个权限（满足其一） */
        public static Rule anyOf(HttpMethod method, String[] authorities, String... patterns) {
            return new Rule(method, authorities, patterns);
        }

        /** 登录即可，不要求额外权限 */
        public static Rule loginOnly(HttpMethod method, String... patterns) {
            return new Rule(method, new String[0], patterns);
        }
    }

    public static final List<Rule> RULES = List.of(
            // ---------- 账号 / 角色 / 权限：按「看、改、重置密码、配权限」拆开 ----------
            // 权限点目录：三个标签页都要拿它渲染勾选框，给任一权限即可
            Rule.anyOf(HttpMethod.GET,
                    new String[]{"PERM:permission:manage", "PERM:permission:assign", "PERM:role:manage"},
                    "/api/admin/permissions"),
            // 角色权限矩阵：只归权限配置
            Rule.of("PERM:permission:manage", "/api/admin/permissions/roles/**"),
            // 账号级授权：可以只给某人「调账号权限」，而不给他动角色矩阵
            Rule.of("PERM:permission:assign", "/api/admin/permissions/users/**"),
            // 账号列表：用户管理页要看，权限配置页的「账号权限」选人也得看
            Rule.anyOf(HttpMethod.GET,
                    new String[]{"PERM:user:view", "PERM:user:manage",
                            "PERM:user:reset-password", "PERM:permission:assign"},
                    "/api/admin/users", "/api/admin/users/**"),
            // 重置密码单独一个点：能改角色不代表能替别人改登录密码
            Rule.of(HttpMethod.PUT, "PERM:user:reset-password", "/api/admin/users/*/reset-password"),
            // 新建账号 / 改角色 / 启用禁用
            Rule.of("PERM:user:manage", "/api/admin/users/**"),
            // 角色目录：下拉要读，增删改归 role:manage
            Rule.anyOf(HttpMethod.GET,
                    new String[]{"PERM:role:manage", "PERM:permission:manage",
                            "PERM:user:view", "PERM:user:manage"},
                    "/api/admin/roles", "/api/admin/roles/**"),
            Rule.of("PERM:role:manage", "/api/admin/roles/**"),
            // 数据库接入：独立权限点，默认只授给 ADMIN；必须排在下一条 /api/admin/** 之前
            Rule.of("PERM:integration:manage", "/api/admin/integration/**"),
            // 兜底：以后新增的 /api/admin 接口默认仍归账号管理
            Rule.of("PERM:user:manage", "/api/admin/**"),

            // 知识库按动作分权：删除 / 上传 / 审核 / 重建索引 / 重算摘要 / 清缓存 / 查看
            Rule.of(HttpMethod.DELETE, "PERM:knowledge:delete", "/api/knowledge/**"),
            // 批量删除用 POST（DELETE 带 body 各网关支持不一致），归到删除权限
            Rule.of(HttpMethod.POST, "PERM:knowledge:delete", "/api/knowledge/delete-batch"),
            Rule.of(HttpMethod.POST, "PERM:knowledge:upload", "/api/knowledge/upload"),
            // 批量导入：目录扫描 + 任务查询/取消，统一归上传权限
            Rule.of(HttpMethod.POST, "PERM:knowledge:upload", "/api/knowledge/import/**"),
            Rule.of(HttpMethod.PUT, "PERM:knowledge:review", "/api/knowledge/review/**"),
            Rule.of(HttpMethod.POST, "PERM:knowledge:reindex",
                    "/api/knowledge/reindex", "/api/knowledge/reindex-terms"),
            Rule.of(HttpMethod.POST, "PERM:knowledge:summary", "/api/knowledge/summaries/build"),
            Rule.of(HttpMethod.POST, "PERM:knowledge:cache", "/api/knowledge/cache/clear"),
            // 检索链路追踪：评测/排障用，单独一个点，默认只有 ADMIN
            Rule.of(HttpMethod.POST, "PERM:knowledge:trace", "/api/knowledge/trace"),
            // 知识图谱：重建归"重建索引"，看板与调试查询归"查看知识库"
            Rule.of(HttpMethod.POST, "PERM:knowledge:reindex", "/api/graph/rebuild"),
            Rule.anyOf(HttpMethod.GET, new String[]{"PERM:knowledge:view", "PERM:knowledge:reindex"},
                    "/api/graph/stats"),
            Rule.anyOf(HttpMethod.POST, new String[]{"PERM:knowledge:view", "PERM:knowledge:reindex"},
                    "/api/graph/query"),
            // 列表/详情：只读浏览靠 knowledge:view，但只要有任何一个"能对文档动手"的权限，
            // 也得能先把列表打开——否则给了「上传资料」却没有页面可进，等于没给
            Rule.anyOf(HttpMethod.GET,
                    new String[]{"PERM:knowledge:view", "PERM:knowledge:upload", "PERM:knowledge:review",
                            "PERM:knowledge:delete", "PERM:knowledge:reindex",
                            "PERM:knowledge:summary", "PERM:knowledge:cache"},
                    "/api/knowledge/**"),

            // 问答与会话
            Rule.of(HttpMethod.POST, "PERM:chat:ask", "/api/chat/ask", "/api/chat/stream"),
            Rule.of("PERM:chat:history", "/api/chat/history", "/api/chat/session/**"),
            // 批量删除：和单条删除共用 chat:history。路径用复数 sessions，
            // 避免被上面 /api/chat/session/** 那条更宽的规则遮蔽（数量级也只在自己名下删）
            Rule.of(HttpMethod.POST, "PERM:chat:history", "/api/chat/sessions/batch-delete"),

            Rule.of(HttpMethod.GET, "PERM:nav:view", "/api/navigation/**"),
            Rule.of("PERM:memory:view", "/api/memory/**"),
            // 缺口转待办是运营动作，必须排在下面 POST /api/feedback/**（学生可提交评价）之前，
            // 否则学生凭 feedback:submit 也能把问题塞进部门答疑池
            Rule.of(HttpMethod.POST, "PERM:feedback:handle", "/api/feedback/answer/gaps/promote"),
            Rule.of(HttpMethod.POST, "PERM:feedback:submit", "/api/feedback/**"),

            // 部门清单：读对所有登录用户开放（学生提交待解答时要选部门）。
            // 例外：部门下的账号名单与候选账号属于人事信息——看要 dept:view，改要 dept:member，
            // 都必须排在上面那条通配 GET 之前，否则学生也能拉到全校账号名。
            Rule.anyOf(HttpMethod.GET,
                    new String[]{"PERM:dept:view", "PERM:dept:manage"},
                    "/api/departments/*/accounts",
                    "/api/departments/*/accounts/candidates"),
            Rule.loginOnly(HttpMethod.GET, "/api/departments/**"),
            Rule.anyOf(HttpMethod.PUT,
                    new String[]{"PERM:dept:member", "PERM:dept:manage"},
                    "/api/departments/*/accounts/*"),
            Rule.anyOf(HttpMethod.DELETE,
                    new String[]{"PERM:dept:member", "PERM:dept:manage"},
                    "/api/departments/*/accounts/*"),
            // 部门本身的增删改 + 部门管理员账号
            Rule.of("PERM:dept:manage", "/api/departments/**"),

            // 待解答：提交 / 回答 / 列表。
            // 列表的数据范围（全部 / 本部门+公共池 / 只看自己）在 Service 内判定
            Rule.of(HttpMethod.POST, "PERM:pending:submit",
                    "/api/pending-questions", "/api/pending-questions/"),
            Rule.of(HttpMethod.PUT, "PERM:pending:answer", "/api/pending-questions/**"),
            Rule.loginOnly(HttpMethod.GET, "/api/pending-questions/**"),

            Rule.of("PERM:stats:view", "/api/statistics/**"),
            Rule.of("PERM:log:view", "/api/operation-logs/**"),
            Rule.of("PERM:system:view", "/api/system/**"),

            // 办事导航：查在 chat 那组之外单独给 nav:view，增删改要 nav:manage
            // 高频问答沉淀的候选卡片和导航是一件事：扫描、审核、上架都归导航维护
            Rule.of("PERM:nav:manage", "/api/nav-candidates/**"),
            Rule.of(HttpMethod.POST, "PERM:nav:manage", "/api/navigation/**"),
            Rule.of(HttpMethod.PUT, "PERM:nav:manage", "/api/navigation/**"),
            Rule.of(HttpMethod.DELETE, "PERM:nav:manage", "/api/navigation/**"),

            Rule.of(HttpMethod.PUT, "PERM:feedback:handle", "/api/feedback/handle/**"),
            // 答案评价看板 / 缺口清单 / 差评明细属于运营数据；提交评价与查"我评过什么"不做限制
            Rule.of(HttpMethod.GET, "PERM:feedback:view",
                    "/api/feedback/answer/stats",
                    "/api/feedback/answer/gaps",
                    "/api/feedback/answer/recent"),

            // ---- 以下接口有意对全体登录用户开放，显式写出来而不是靠兜底 ----
            // 个人中心：看自己的资料、改自己的密码
            Rule.loginOnly(HttpMethod.GET, "/api/user/**"),
            Rule.loginOnly(HttpMethod.POST, "/api/user/**"),
            // 顶栏展示的模型名，取不到也不影响功能
            Rule.loginOnly(HttpMethod.GET, "/api/chat/model-info"),
            // 依据原文：按文档名反查正文，能看见回答就该能读出处
            Rule.loginOnly(HttpMethod.POST, "/api/chat/source-content"),
            // 我提过的意见 / 我评过的回答：数据范围在 Service 内按角色过滤
            Rule.loginOnly(HttpMethod.GET, "/api/feedback/list"),
            Rule.loginOnly(HttpMethod.GET, "/api/feedback/answer/mine")
    );

    /** 链式配置之前就放行的路径（匿名可访问），供覆盖度检查跳过 */
    public static final List<String> PUBLIC_PATTERNS = List.of(
            "/api/auth/**",
            "/api/health"
    );

    /** 公开路径之外，只需要 system:view 的详细健康信息 */
    public static final String HEALTH_DETAILS = "/api/health/details";
    public static final String HEALTH_DETAILS_AUTHORITY = "PERM:system:view";
}
