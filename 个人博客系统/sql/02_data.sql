USE Blog_System;

-- =====================
-- 用户数据
-- =====================
INSERT INTO `user` (`id`, `username`, `password`, `email`, `avatar`, `create_time`) VALUES
(1, 'admin', 'admin123', 'admin@qingyao.com', '/uploads/avatars/admin_1450575459.jpg', '2025-01-01 10:00:00');

-- =====================
-- 分类数据
-- =====================
INSERT INTO `category` (`id`, `name`, `description`, `create_time`) VALUES
(1, '技术笔记', '记录日常开发中的技术要点和心得体会', '2025-01-01 10:00:00'),
(2, '生活随笔', '记录生活中的点滴感悟', '2025-01-05 10:00:00'),
(3, '前端开发', 'HTML、CSS、JavaScript等前端技术相关', '2025-01-10 10:00:00'),
(4, '后端开发', 'Java、Spring、数据库等后端技术相关', '2025-01-10 10:00:00'),
(5, '读书心得', '读书笔记和读后感分享', '2025-02-01 10:00:00');

-- =====================
-- 文章数据
-- =====================
INSERT INTO `article` (`id`, `title`, `content`, `category_id`, `view_count`, `author_id`, `create_time`, `update_time`, `status`, `is_hidden`) VALUES
(1, 'Spring Boot入门指南', '<h2>什么是Spring Boot</h2><p>Spring Boot是由Pivotal团队提供的全新框架，其设计目的是简化Spring应用的初始搭建和开发过程。</p><p>通过Spring Boot，你可以快速创建独立运行的Spring应用，而不需要大量的XML配置。</p><h2>快速开始</h2><p>1. 使用Spring Initializr创建项目</p><p>2. 添加所需的依赖</p><p>3. 编写主程序类</p><p>4. 运行应用</p>', 4, 128, 1, '2025-01-20 10:00:00', '2025-01-20 10:00:00', 'PUBLISHED', 0),
(2, 'MyBatis动态SQL详解', '<h2>动态SQL简介</h2><p>MyBatis的强大特性之一是动态SQL，它允许你根据条件动态地构建SQL语句。</p><h2>常用标签</h2><p><strong>if标签</strong>：用于条件判断</p><p><strong>choose/when/otherwise</strong>：类似于Java的switch语句</p><p><strong>where标签</strong>：自动添加WHERE关键字并去除多余的AND/OR</p><p><strong>foreach标签</strong>：用于循环遍历集合</p>', 4, 86, 1, '2025-02-05 14:00:00', '2025-02-05 14:00:00', 'PUBLISHED', 0),
(3, 'Vue3组合式API实战', '<h2>Composition API</h2><p>Vue3引入了组合式API（Composition API），这是一种全新的编写组件逻辑的方式。</p><h2>核心函数</h2><p><strong>setup()</strong>：组合式API的入口点</p><p><strong>ref()</strong>：创建响应式基本类型数据</p><p><strong>reactive()</strong>：创建响应式对象</p><p><strong>computed()</strong>：计算属性</p><p><strong>watch()</strong>：侦听器</p>', 3, 95, 3, '2025-02-15 09:30:00', '2025-02-15 09:30:00', 'PUBLISHED', 0),
(4, 'MySQL索引优化技巧', '<h2>为什么需要索引</h2><p>索引是数据库优化的重要手段，合理使用索引可以大幅提升查询性能。</p><h2>索引类型</h2><p><strong>B+Tree索引</strong>：最常用的索引类型</p><p><strong>Hash索引</strong>：适用于等值查询</p><p><strong>全文索引</strong>：用于全文搜索</p><h2>优化建议</h2><p>1. 为WHERE、JOIN、ORDER BY的列创建索引</p><p>2. 避免在索引列上使用函数</p><p>3. 注意最左前缀原则</p>', 4, 210, 1, '2025-03-01 11:00:00', '2025-03-01 11:00:00', 'PUBLISHED', 0),
(5, '周末爬山记', '<h2>出发</h2><p>周末天气晴朗，决定去爬附近的山。早上六点起床，准备好水和干粮就出发了。</p><h2>途中风景</h2><p>山路两旁开满了野花，空气清新宜人。沿途遇到了不少同样来爬山的朋友。</p><h2>山顶风光</h2><p>经过两个小时的攀登，终于到达了山顶。俯瞰山下，城市尽收眼底，所有的疲惫都值了。</p>', 2, 67, 2, '2025-03-10 18:00:00', '2025-03-10 18:00:00', 'PUBLISHED', 0),
(6, 'CSS Grid布局完全指南', '<h2>Grid布局简介</h2><p>CSS Grid是一种强大的二维布局系统，让复杂的页面布局变得简单。</p><h2>基本概念</h2><p><strong>grid-container</strong>：网格容器</p><p><strong>grid-item</strong>：网格项目</p><p><strong>grid-line</strong>：网格线</p><p><strong>grid-track</strong>：网格轨道</p><h2>常用属性</h2><p>display: grid; grid-template-columns; grid-template-rows; gap;</p>', 3, 73, 3, '2025-03-15 10:00:00', '2025-03-15 10:00:00', 'PUBLISHED', 0),
(7, '《代码整洁之道》读后感', '<h2>核心观点</h2><p>代码应该像散文一样可读。好的代码不需要注释来解释它在做什么。</p><h2>命名规范</h2><p>名字要揭示意图，变量名应该告诉你：它为什么存在、它做什么、它该怎么用。</p><h2>函数设计</h2><p>函数应该短小，只做一件事，并且做好这件事。减少函数的参数数量。</p><h2>感悟</h2><p>写代码不仅仅是让程序能运行，更重要的是让代码易于理解和维护。</p>', 5, 152, 4, '2025-03-20 20:00:00', '2025-03-20 20:00:00', 'PUBLISHED', 0),
(8, 'Docker容器化部署实践', '<h2>为什么使用Docker</h2><p>Docker解决了"在我机器上能跑"的问题，让应用的部署和迁移变得简单一致。</p><h2>核心概念</h2><p><strong>镜像(Image)</strong>：应用及其运行环境的模板</p><p><strong>容器(Container)</strong>：镜像的运行实例</p><p><strong>Dockerfile</strong>：构建镜像的脚本</p><h2>Dockerfile示例</h2><p>FROM openjdk:17-jdk-slim</p><p>COPY target/app.jar app.jar</p><p>ENTRYPOINT ["java", "-jar", "/app.jar"]</p>', 1, 189, 1, '2025-04-01 09:00:00', '2025-04-01 09:00:00', 'PUBLISHED', 0),
(9, 'Git工作流最佳实践', '<h2>分支策略</h2><p>推荐使用Git Flow或GitHub Flow作为分支管理策略。</p><h2>提交规范</h2><p>使用约定式提交（Conventional Commits）：</p><p>feat: 新功能</p><p>fix: 修复bug</p><p>docs: 文档更新</p><p>style: 代码格式调整</p><p>refactor: 代码重构</p>', 1, 98, 2, '2025-04-10 15:00:00', '2025-04-10 15:00:00', 'PUBLISHED', 0),
(10, 'JavaScript异步编程详解', '<h2>异步编程演进</h2><p>从回调函数到Promise，再到async/await，JavaScript的异步编程方式在不断进化。</p><h2>Promise</h2><p>Promise是异步编程的基础，表示一个异步操作的最终结果。</p><h2>async/await</h2><p>async/await让异步代码看起来像同步代码，大大提高了可读性。</p><p>async function fetchData() { const res = await fetch(url); return res.json(); }</p>', 3, 134, 4, '2025-04-20 11:00:00', '2025-04-20 11:00:00', 'PUBLISHED', 0);

-- =====================
-- 评论数据
-- =====================
INSERT INTO `comment` (`id`, `article_id`, `nickname`, `content`, `create_time`, `parent_id`, `level`, `status`) VALUES
-- 文章1的评论
(1, 1, '小明', '写得很好，Spring Boot确实很方便！', '2025-01-21 09:00:00', NULL, 0, 'APPROVED'),
(2, 1, '小红', '请问如何配置多环境呢？', '2025-01-21 10:30:00', NULL, 0, 'APPROVED'),
(3, 1, 'admin', '可以使用application-{profile}.yml来配置多环境，后续我会写一篇专门的文章介绍。', '2025-01-21 11:00:00', 2, 1, 'APPROVED'),
(4, 1, '小红', '好的，期待！', '2025-01-21 11:30:00', 3, 2, 'APPROVED'),

-- 文章2的评论
(5, 2, '开发者小李', '动态SQL是MyBatis最强大的功能之一，写得详细！', '2025-02-06 08:00:00', NULL, 0, 'APPROVED'),
(6, 2, '新手上路', 'foreach标签的用法能再详细一些吗？', '2025-02-06 14:00:00', NULL, 0, 'APPROVED'),
(7, 2, 'admin', '好的，我后续会补充更多示例。', '2025-02-06 15:00:00', 6, 1, 'APPROVED'),

-- 文章4的评论
(8, 4, 'DBA老王', '索引优化讲得很到位，最左前缀原则很多人容易忽略。', '2025-03-02 09:00:00', NULL, 0, 'APPROVED'),
(9, 4, '学习者', '请问联合索引的顺序有什么讲究吗？', '2025-03-02 10:00:00', NULL, 0, 'APPROVED'),
(10, 4, 'admin', '联合索引的顺序应该根据查询频率和区分度来决定，区分度高的列放在前面。', '2025-03-02 11:00:00', 9, 1, 'APPROVED'),

-- 文章7的评论
(11, 7, '爱读书的人', '这本书确实经典，我也读了很多遍。', '2025-03-21 08:00:00', NULL, 0, 'APPROVED'),
(12, 7, '程序员小白', '函数设计那部分很有启发，感谢分享！', '2025-03-21 10:00:00', NULL, 0, 'APPROVED'),

-- 文章8的评论
(13, 8, '运维小张', 'Docker部署确实方便多了，我们团队已经在用了。', '2025-04-02 09:00:00', NULL, 0, 'APPROVED'),
(14, 8, '初学者', 'Dockerfile里的ENTRYPOINT和CMD有什么区别？', '2025-04-02 14:00:00', NULL, 0, 'APPROVED'),
(15, 8, 'admin', 'ENTRYPOINT不容易被覆盖，适合定义入口命令；CMD可以被docker run的参数覆盖，适合定义默认参数。', '2025-04-02 15:00:00', 14, 1, 'APPROVED'),

-- 一条待审核评论
(16, 1, '路人甲', '这篇文章太棒了，学到了很多！', '2025-04-25 20:00:00', NULL, 0, 'PENDING');
