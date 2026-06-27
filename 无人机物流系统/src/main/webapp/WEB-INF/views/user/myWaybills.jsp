<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>我的运单 - 无人机货物运送系统</title>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
    <style>
        * {
            margin: 0;
            padding: 0;
            box-sizing: border-box;
        }

        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            line-height: 1.5;
            min-height: 100vh;
            position: relative;
            background: #f5f5f7;
            padding: 0;
        }

        /* 噪点背景层 */
        body::before {
            content: "";
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            pointer-events: none;
            z-index: 0;
            background-image: radial-gradient(circle at 25% 40%, rgba(0, 0, 0, 0.02) 1px, transparent 1px),
            radial-gradient(circle at 75% 85%, rgba(0, 0, 0, 0.015) 1px, transparent 1px),
            radial-gradient(circle at 10% 70%, rgba(0, 0, 0, 0.01) 1px, transparent 1px),
            radial-gradient(circle at 92% 30%, rgba(0, 0, 0, 0.02) 1px, transparent 1px);
            background-size: 40px 40px, 35px 35px, 45px 45px, 50px 50px;
            background-repeat: repeat;
        }

        body::after {
            content: "";
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            pointer-events: none;
            z-index: 0;
            background-image: radial-gradient(circle, rgba(0, 0, 0, 0.008) 0.8px, transparent 0.8px);
            background-size: 22px 22px;
            background-repeat: repeat;
        }

        /* 内容在噪点之上 */
        .container, .header {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 */
        .header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            padding: 0 40px;
            height: 68px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            border-bottom: 1px solid rgba(255, 255, 255, 0.2);
            position: sticky;
            top: 0;
            z-index: 50;
        }

        .logo {
            font-size: 18px;
            font-weight: 600;
            color: white;
        }

        .logo i {
            color: white;
            margin-right: 8px;
            font-size: 20px;
        }

        .user-area {
            display: flex;
            align-items: center;
            gap: 24px;
            font-size: 15px;
        }

        .username {
            color: rgba(255, 255, 255, 0.95);
        }

        .logout-btn {
            color: rgba(255, 255, 255, 0.95);
            text-decoration: none;
            padding: 6px 16px;
            border-radius: 30px;
            transition: all 0.2s;
            font-size: 14px;
            background: rgba(255, 255, 255, 0.2);
        }

        .logout-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            color: white;
        }

        .container {
            max-width: 1400px;
            margin: 32px auto;
            padding: 0 32px;
        }

        /* 页面标题 */
        .page-title {
            color: #1d1d1f;
            font-size: 24px;
            font-weight: 600;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .page-title i {
            color: #3b82f6;
            font-size: 26px;
        }

        /* 操作栏 */
        .action-bar {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 24px;
            gap: 16px;
        }

        /* 提交新运单按钮 */
        .submit-btn {
            display: inline-block;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 10px 24px;
            border-radius: 36px;
            text-decoration: none;
            font-weight: 500;
            font-size: 14px;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .submit-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        /* 搜索表单样式 */
        .search-form {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 24px;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            gap: 16px;
            flex-wrap: wrap;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .search-item {
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .search-item label {
            font-size: 14px;
            color: #6c6c70;
            white-space: nowrap;
            font-weight: 500;
        }

        .search-item input,
        .search-item select {
            padding: 10px 14px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            background: rgba(255, 255, 255, 0.9);
            transition: all 0.2s;
        }

        .search-item input:focus,
        .search-item select:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .search-btn, .reset-btn {
            padding: 10px 20px;
            border: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
        }

        .search-btn {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .search-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .reset-btn {
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
        }

        .reset-btn:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
        }

        /* 表格样式 */
        .waybill-table {
            width: 100%;
            border-collapse: collapse;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            overflow: hidden;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .waybill-table th {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 16px;
            text-align: center;
            font-weight: 600;
            font-size: 14px;
        }

        .waybill-table td {
            padding: 16px;
            text-align: center;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
            color: #1d1d1f;
            font-size: 14px;
        }

        .waybill-table tr:last-child td {
            border-bottom: none;
        }

        .waybill-table tr:hover {
            background-color: rgba(245, 245, 247, 0.5);
        }

        .empty-tip {
            padding: 40px !important;
            color: #86868b;
            font-size: 15px;
        }

        /* 状态标签样式 */
        .status-tag {
            display: inline-block;
            padding: 6px 14px;
            border-radius: 30px;
            font-size: 13px;
            font-weight: 500;
        }

        .status-pending { /* 待审核 */
            background-color: rgba(255, 193, 7, 0.15);
            color: #ff9800;
        }

        .status-delivering { /* 运送中 */
            background-color: rgba(76, 175, 80, 0.15);
            color: #4caf50;
        }

        .status-completed { /* 已完成 */
            background-color: rgba(33, 150, 243, 0.15);
            color: #2196f3;
        }

        .status-canceled { /* 已取消 */
            background-color: rgba(244, 67, 54, 0.15);
            color: #f44336;
        }

        .status-error { /* 异常/拒绝 */
            background-color: rgba(233, 30, 99, 0.15);
            color: #e91e63;
        }

        /* 操作链接样式 */
        .action-link {
            color: #3b82f6;
            text-decoration: none;
            margin: 0 8px;
            font-size: 14px;
            transition: all 0.2s;
            font-weight: 500;
            padding: 6px 12px;
            border-radius: 8px;
        }

        .action-link:hover {
            color: #2563eb;
            background: rgba(59, 130, 246, 0.1);
        }
        
        /* 轨迹链接样式 */
        .trace-link {
            color: #3b82f6;
            text-decoration: none;
            font-size: 14px;
            transition: all 0.2s;
            font-weight: 500;
            padding: 6px 12px;
            border-radius: 8px;
        }
        
        .trace-link:hover {
            color: #2563eb;
            background: rgba(59, 130, 246, 0.1);
        }
        /* 返回链接样式 */
        .back-link {
            text-align: center;
            margin-top: 32px;
            padding-top: 24px;
            border-top: 1px solid rgba(240, 240, 242, 0.8);
        }

        .back-link a {
            color: #3b82f6;
            text-decoration: none;
            font-weight: 500;
            font-size: 14px;
            padding: 10px 24px;
            border-radius: 36px;
            transition: all 0.2s;
            display: inline-block;
            border: 2px solid rgba(59, 130, 246, 0.3);
            background: rgba(255, 255, 255, 0.9);
        }

        .back-link a:hover {
            color: white;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            border-color: #3b82f6;
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
        }
        
        .back-link a i {
            margin-right: 6px;
            font-size: 14px;
            transition: transform 0.2s;
        }
        
        .back-link a:hover i {
            transform: translateX(-3px);
        }
        
        /* 消息提示 */
        .msg-box {
            padding: 14px 20px;
            border-radius: 16px;
            text-align: center;
            font-size: 14px;
            font-weight: 500;
            margin-bottom: 16px;
            border: 1px solid;
        }
        
        .error-msg {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            border-color: rgba(233, 30, 99, 0.2);
        }
        
        .success-msg {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            border-color: rgba(76, 175, 80, 0.2);
        }
    </style>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<!-- 顶部导航 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <div class="user-area">
        <span class="username">${loginUser.username}</span>
        <a href="${pageContext.request.contextPath}/user/index" class="logout-btn">返回首页</a>
    </div>
</div>

<div class="container">
    <!-- 页面标题 -->
    <h2 class="page-title">
        <i class="fas fa-list-alt"></i> 我的运单
    </h2>

    <!-- 操作栏 -->
    <div class="action-bar">
        <a href="${pageContext.request.contextPath}/user/toSubmitWaybill" class="submit-btn">
            <i class="fas fa-plus-circle"></i> 提交新运单
        </a>
    </div>

    <!-- ========== 【核心修复】搜索表单action路径修正 ========== -->
    <form class="search-form" action="${pageContext.request.contextPath}/user/myWaybills" method="get">
        <div class="search-item">
            <label>运单编号：</label>
            <input type="text" name="waybillCode" placeholder="请输入运单编号" value="${param.waybillCode}">
        </div>
        <div class="search-item">
            <label>货物名称：</label>
            <input type="text" name="goodsName" placeholder="请输入货物名称" value="${param.goodsName}">
        </div>
        <div class="search-item">
            <label>运单状态：</label>
            <select name="status">
                <option value="">全部状态</option>
                <option value="0" ${param.status == '0' ? 'selected' : ''}>待审核</option>
                <option value="1" ${param.status == '1' ? 'selected' : ''}>运送中</option>
                <option value="3" ${param.status == '3' ? 'selected' : ''}>已完成</option>
                <option value="4" ${param.status == '4' ? 'selected' : ''}>已取消</option>
            </select>
        </div>
        <button type="submit" class="search-btn">
            <i class="fa fa-search"></i> 搜索
        </button>
        <button type="button" class="reset-btn" onclick="resetSearch()">
            <i class="fa fa-refresh"></i> 重置
        </button>
    </form>

    <!-- 运单表格 -->
    <table class="waybill-table">
        <thead>
        <tr>
            <th>运单编号</th>
            <th>货物名称</th>
            <th>状态</th>
            <th>操作</th>
            <th>物流轨迹</th>
        </tr>
        </thead>
        <tbody>
        <c:choose>
            <c:when test="${empty waybills}">
                <tr>
                    <td colspan="5" class="empty-tip">
                        <i class="fa fa-inbox" style="font-size: 30px; margin-bottom: 10px; display: block;"></i>
                        暂无运单数据，快去创建第一个运单吧！
                    </td>
                </tr>
            </c:when>
            <c:otherwise>
                <c:forEach items="${waybills}" var="w">
                    <tr>
                        <td>${w.waybillCode}</td>
                        <td>${w.goodsName}</td>
                        <td>
                            <c:choose>
                                <c:when test="${w.status == 0}">
                                    <span class="status-tag status-pending">待审核</span>
                                </c:when>
                                <c:when test="${w.status == 1}">
                                    <span class="status-tag status-delivering">运送中</span>
                                </c:when>
                                <c:when test="${w.status == 3}">
                                    <span class="status-tag status-completed">已完成</span>
                                </c:when>
                                <c:when test="${w.status == 4}">
                                    <span class="status-tag status-canceled">已取消</span>
                                </c:when>
                                <c:when test="${w.status == 5}">
                                    <span class="status-tag status-error">拒绝</span>
                                </c:when>
                            </c:choose>
                        </td>
                        <td>
                            <a href="${pageContext.request.contextPath}/user/waybillDetail/${w.id}" class="action-link">
                                <i class="fa fa-eye"></i> 详情
                            </a>
                            <c:if test="${w.status == 0}">
                                <a href="${pageContext.request.contextPath}/user/cancelWaybill/${w.id}"
                                   class="action-link cancel-link"
                                   onclick="return confirm('确定取消该运单吗？')">
                                    <i class="fa fa-times-circle"></i> 取消
                                </a>
                            </c:if>
                            <!-- 新增：仅在已取消状态显示删除按钮 -->
                            <c:if test="${w.status == 4}">
                                <a href="${pageContext.request.contextPath}/user/deleteWaybill/${w.id}"
                                   class="action-link" style="color:#607d8b;"
                                   onclick="return confirm('确定删除该已取消运单吗？此操作不可恢复！')">
                                    <i class="fa fa-trash"></i> 删除
                                </a>
                            </c:if>
                        </td>
                        <td>
                            <c:choose>
                                <c:when test="${w.status == 1}">
                                    <a href="${pageContext.request.contextPath}/user/traceDetail/${w.id}" class="trace-link">
                                        <i class="fa fa-map-marker"></i> 查看轨迹
                                    </a>
                                </c:when>
                                <c:otherwise>
                                    <span style="color:#999;">暂无轨迹</span>
                                </c:otherwise>
                            </c:choose>
                        </td>
                    </tr>
                </c:forEach>
            </c:otherwise>
        </c:choose>
        </tbody>
    </table>

    <!-- 消息提示 -->
    <c:if test="${not empty msg}">
        <div class="msg-box error-msg">${msg}</div>
    </c:if>
    <c:if test="${not empty successMsg}">
        <div class="msg-box success-msg">${successMsg}</div>
    </c:if>
</div>

<script>
    // 重置搜索表单
    function resetSearch() {
        document.querySelector('input[name="waybillCode"]').value = '';
        document.querySelector('input[name="goodsName"]').value = '';
        document.querySelector('select[name="status"]').selectedIndex = 0;
        document.querySelector('.search-form').submit();
    }
</script>

</body>
</html>