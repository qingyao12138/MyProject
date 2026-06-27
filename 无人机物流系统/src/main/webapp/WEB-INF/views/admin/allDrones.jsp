<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>所有无人机信息 - 无人机货物运送系统</title>
    <%@ include file="/WEB-INF/views/common/header.jsp" %>
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            line-height: 1.5;
            min-height: 100vh;
            position: relative;
            background: #f5f5f7;
        }

        /* 所有主要内容在噪点之上 */
        .header, .container {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 - 淡蓝色渐变 */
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

        .header .logo {
            font-size: 18px;
            font-weight: 600;
            color: white;
            display: flex;
            align-items: center;
            gap: 10px;
        }

        .header .logo i {
            font-size: 20px;
            color: white;
        }

        .header .back-nav {
            display: flex;
            align-items: center;
            gap: 8px;
            padding: 6px 16px;
            background: rgba(255, 255, 255, 0.2);
            color: white;
            text-decoration: none;
            border-radius: 30px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
        }

        .header .back-nav:hover {
            background: rgba(255, 255, 255, 0.3);
            color: white;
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

        /* 主容器 */
        .container {
            max-width: 1800px;
            margin: 32px auto;
            padding: 0 32px;
        }

        /* 页面标题 */
        .page-title {
            font-size: 24px;
            color: #1d1d1f;
            font-weight: 600;
            margin-bottom: 24px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 10px;
        }

        .page-title i {
            color: #3b82f6;
            font-size: 26px;
        }
        /* 添加按钮样式 */
        .btn-add {
            display: inline-block;
            padding: 12px 24px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            text-decoration: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }
        .btn-add:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }
        /* 操作按钮样式 */
        .btn-detail, .btn-map, .btn-edit, .btn-delete {
            display: inline-block;
            padding: 8px 16px;
            border-radius: 36px;
            font-size: 13px;
            font-weight: 500;
            text-decoration: none;
            transition: all 0.2s;
            margin: 0 4px;
            color: white;
        }
        .btn-detail {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }
        .btn-map {
            background: linear-gradient(135deg, #10b981 0%, #34d399 100%);
            box-shadow: 0 2px 8px rgba(16, 185, 129, 0.2);
        }
        .btn-edit {
            background: linear-gradient(135deg, #f59e0b 0%, #fbbf24 100%);
            box-shadow: 0 2px 8px rgba(245, 158, 11, 0.2);
        }
        .btn-delete {
            background: linear-gradient(135deg, #ef4444 0%, #f87171 100%);
            box-shadow: 0 2px 8px rgba(239, 68, 68, 0.2);
        }
        .btn-detail:hover, .btn-map:hover, .btn-edit:hover, .btn-delete:hover {
            box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
            transform: translateY(-2px);
        }
        /* 返回按钮 */
        .back-btn {
            display: inline-block;
            margin-top: 24px;
            padding: 12px 24px;
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
            text-decoration: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            border: 2px solid rgba(233, 233, 239, 0.6);
        }

        .back-btn:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
            transform: translateY(-2px);
        }
        /* 表格样式 */
        .drone-table {
            width: 100%;
            border-collapse: collapse;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            overflow: hidden;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
        }
        .drone-table th {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 18px 16px;
            text-align: center;
            font-weight: 600;
            font-size: 15px;
            white-space: nowrap;
        }
        .drone-table td {
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
            padding: 16px 14px;
            text-align: center;
            font-size: 14px;
            color: #1d1d1f;
            vertical-align: middle;
        }
        .drone-table tr {
            transition: all 0.2s ease;
        }
        .drone-table tr:hover {
            background: linear-gradient(90deg, rgba(59, 130, 246, 0.05) 0%, rgba(96, 165, 250, 0.05) 100%);
            transform: scale(1.005);
        }
        .drone-table tr:nth-child(even) {
            background: rgba(248, 249, 250, 0.5);
        }
        /* 状态样式 */
        .status-0 { color: #10b981; font-weight: 600; }
        .status-1 { color: #3b82f6; font-weight: 600; }
        .status-2 { color: #ef4444; font-weight: 600; }
        .status-3 { color: #f59e0b; font-weight: 600; }
        .status-9 { color: #6c6c70; font-weight: 600; }

        .status-tag {
            display: inline-block;
            padding: 6px 16px;
            border-radius: 30px;
            background-color: rgba(16, 185, 129, 0.1);
        }
        /* 空数据提示 */
        .empty-tip {
            text-align: center;
            padding: 50px;
            color: #999;
            font-size: 16px;
        }
        /* 确认对话框样式 */
        .confirm-dialog {
            position: fixed;
            top: 50%;
            left: 50%;
            transform: translate(-50%, -50%);
            background: white;
            padding: 30px;
            border-radius: 10px;
            box-shadow: 0 10px 40px rgba(0, 0, 0, 0.2);
            z-index: 1000;
            display: none;
        }
        .confirm-dialog h3 {
            margin-bottom: 15px;
            color: #d32f2f;
        }
        .confirm-dialog p {
            margin-bottom: 20px;
            color: #333;
        }
        .confirm-dialog button {
            padding: 8px 20px;
            border-radius: 6px;
            border: none;
            cursor: pointer;
            font-size: 14px;
            margin-right: 10px;
        }
        .confirm-btn {
            background: linear-gradient(135deg, #d32f2f 0%, #f44336 100%);
            color: white;
        }
        .cancel-btn {
            background: linear-gradient(135deg, #78909c 0%, #90a4ae 100%);
            color: white;
        }
        .overlay {
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            background: rgba(0, 0, 0, 0.5);
            z-index: 999;
            display: none;
        }
        /* 提示消息样式 */
        .alert {
            padding: 15px 20px;
            border-radius: 8px;
            margin-bottom: 20px;
            text-align: center;
            font-size: 14px;
            animation: slideDown 0.3s ease-out;
        }
        .alert-success {
            background: #d4edda;
            color: #155724;
            border: 1px solid #c3e6cb;
        }
        .alert-danger {
            background: #f8d7da;
            color: #721c24;
            border: 1px solid #f5c6cb;
        }
        @keyframes slideDown {
            from {
                opacity: 0;
                transform: translateY(-20px);
            }
            to {
                opacity: 1;
                transform: translateY(0);
            }
        }

        /* 电量和航程样式 */
        .power {
            color: #00acc1;
            font-weight: 600;
        }
        .distance {
            color: #689f38;
            font-weight: 600;
        }
        /* 分割线 */
        hr {
            border: none;
            border-top: 1px solid #e0f7fa;
            margin: 20px 0;
        }
        /* 搜索栏样式 */
        .search-bar {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            padding: 24px 28px;
            border-radius: 24px;
            margin-bottom: 24px;
            width: 100%;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }
        .search-bar form {
            display: flex;
            align-items: center;
            gap: 16px;
            flex-wrap: wrap;
        }
        .search-bar select, .search-bar input {
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            background: rgba(255, 255, 255, 0.9);
            transition: all 0.2s;
        }
        .search-bar select:focus, .search-bar input:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }
        .search-bar select {
            min-width: 160px;
        }
        .search-bar input {
            flex: 1;
            min-width: 250px;
        }
        .search-bar button {
            padding: 12px 24px;
            border: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 8px;
            min-width: 100px;
            justify-content: center;
        }
        .btn-search {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }
        .btn-search:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }
        .btn-reset {
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
        }
        .btn-reset:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
        }
    </style>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<!-- 统一顶部导航 -->
<div class="header">
    <div class="logo">
        <i class="fas fa-drone"></i> 无人机货物运送系统
    </div>
    <a href="${pageContext.request.contextPath}/admin/index" class="back-nav">
        <i class="fas fa-arrow-left"></i> 返回首页
    </a>
</div>

<!-- 主体内容 -->
<div class="container">
    <div class="page-title">
        <div style="display: flex; align-items: center; gap: 10px;">
            <i class="fa fa-plane"></i> 无人机管理
        </div>
        <a href="${pageContext.request.contextPath}/admin/toAddDrone" class="btn-add">
            <i class="fa fa-plus"></i> 添加新无人机
        </a>
    </div>

    <%-- 提示信息 - 使用 JSTL 的 c:remove 确保只显示一次 --%>
    <c:if test="${not empty successMsg}">
        <div class="alert alert-success" id="successAlert">
            <i class="fa fa-check-circle"></i> ${successMsg}
        </div>
        <c:remove var="successMsg" scope="session" />
        <script>
            // 3 秒后自动淡出并移除提示
            setTimeout(() => {
                const alert = document.getElementById('successAlert');
                if (alert) {
                    alert.style.transition = 'opacity 0.5s';
                    alert.style.opacity = '0';
                    setTimeout(() => alert.remove(), 500);
                }
            }, 3000);
        </script>
    </c:if>
    <c:if test="${not empty errorMsg}">
        <div class="alert alert-danger" id="errorAlert">
            <i class="fa fa-exclamation-triangle"></i> ${errorMsg}
        </div>
        <c:remove var="errorMsg" scope="session" />
        <script>
            // 错误提示 5 秒后自动淡出
            setTimeout(() => {
                const alert = document.getElementById('errorAlert');
                if (alert) {
                    alert.style.transition = 'opacity 0.5s';
                    alert.style.opacity = '0';
                    setTimeout(() => alert.remove(), 500);
                }
            }, 5000);
        </script>
    </c:if>

    <%-- 搜索和筛选栏 --%>
    <div class="search-bar">
        <form action="${pageContext.request.contextPath}/admin/allDrones" method="get">
            <select name="status">
                <option value="">全部状态</option>
                <option value="0" ${selectedStatus == 0 ? 'selected' : ''}>空闲</option>
                <option value="1" ${selectedStatus == 1 ? 'selected' : ''}>忙碌</option>
                <option value="2" ${selectedStatus == 2 ? 'selected' : ''}>故障</option>
                <option value="3" ${selectedStatus == 3 ? 'selected' : ''}>维护</option>
            </select>
            <input type="text" name="keyword" placeholder="无人机编号/类型模糊搜索" value="${keyword}">
            <button type="submit" class="btn-search">
                <i class="fa fa-search"></i> 搜索
            </button>
            <button type="button" class="btn-reset" onclick="window.location.href='${pageContext.request.contextPath}/admin/allDrones'">
                <i class="fa fa-refresh"></i> 重置
            </button>
        </form>
    </div>

    <!-- 无人机信息表格 -->
    <table class="drone-table">
        <thead>
        <tr>
            <th>无人机编号</th>
            <th>状态</th>
            <th>剩余电量 (%)</th>
            <th>最大载重 (kg)</th>
            <th>剩余航程 (km)</th>
            <th>飞行轨迹</th>
            <th>详情</th>
            <th>操作</th>
        </tr>
        </thead>
        <tbody>
        <c:choose>
            <c:when test="${empty drones}">
                <tr>
                    <td colspan="8" class="empty-tip">
                        <i class="fa fa-info-circle"></i> 暂无无人机数据
                    </td>
                </tr>
            </c:when>
            <c:otherwise>
                <c:forEach items="${drones}" var="drone">
                    <tr>
                        <td>${drone.droneCode}</td>
                        <td>
                <span class="status-tag">
                  <c:choose>
                      <c:when test="${drone.status == 0}">
                          <i class="fa fa-check-circle"></i> <span class="status-0">空闲</span>
                      </c:when>
                      <c:when test="${drone.status == 1}">
                          <i class="fa fa-spinner fa-spin"></i> <span class="status-1">忙碌</span>
                      </c:when>
                      <c:when test="${drone.status == 2}">
                          <i class="fa fa-exclamation-triangle"></i> <span class="status-2">故障</span>
                      </c:when>
                      <c:when test="${drone.status == 3}">
                          <i class="fa fa-wrench"></i> <span class="status-3">维护</span>
                      </c:when>
                      <c:otherwise>
                          <i class="fa fa-question-circle"></i> <span class="status-9">未知</span>
                      </c:otherwise>
                  </c:choose>
                </span>
                        </td>
                        <td class="power">${drone.remainingPower}%</td>
                        <td>${drone.maxLoad}</td>
                        <td class="distance">${drone.remainingDistance}km</td>
                        <td>
                            <c:choose>
                                <c:when test="${drone.status == 1}">
                                    <a href="${pageContext.request.contextPath}/admin/dronePlace/${drone.id}" class="btn-map">
                                        <i class="fa fa-route"></i> 查看轨迹
                                    </a>
                                </c:when>
                                <c:otherwise>
                                    <span style="color: #999;">无</span>
                                </c:otherwise>
                            </c:choose>
                        </td>
                        <td>
                            <a href="${pageContext.request.contextPath}/admin/droneDetail/${drone.id}" class="btn-detail">
                                <i class="fa fa-eye"></i> 详情
                            </a>
                        </td>
                        <td>
                            <a href="${pageContext.request.contextPath}/admin/toEditDrone/${drone.id}" class="btn-edit">
                                <i class="fa fa-edit"></i> 编辑
                            </a>
                            <a href="javascript:void(0);" onclick="showDeleteConfirm(${drone.id})" class="btn-delete">
                                <i class="fa fa-trash"></i> 删除
                            </a>
                        </td>
                    </tr>
                </c:forEach>
            </c:otherwise>
        </c:choose>
        </tbody>
    </table>
</div>

<!-- 删除确认对话框 -->
<div class="overlay" id="overlay"></div>
<div class="confirm-dialog" id="confirmDialog">
    <h3><i class="fa fa-exclamation-triangle"></i> 确认删除</h3>
    <p>确定要删除该无人机吗？此操作不可恢复！</p>
    <button class="confirm-btn" id="confirmDelete">确认删除</button>
    <button class="cancel-btn" onclick="hideDeleteConfirm()">取消</button>
</div>

<script>
    let deleteUrl = '';

    function showDeleteConfirm(droneId) {
        deleteUrl = '${pageContext.request.contextPath}/admin/deleteDrone/' + droneId;
        document.getElementById('overlay').style.display = 'block';
        document.getElementById('confirmDialog').style.display = 'block';
    }

    function hideDeleteConfirm() {
        document.getElementById('overlay').style.display = 'none';
        document.getElementById('confirmDialog').style.display = 'none';
        deleteUrl = '';
    }

    document.getElementById('confirmDelete').addEventListener('click', function() {
        if (deleteUrl) {
            window.location.href = deleteUrl;
        }
    });

    // 点击遮罩层关闭对话框
    document.getElementById('overlay').addEventListener('click', hideDeleteConfirm);
</script>
</body>
</html>
