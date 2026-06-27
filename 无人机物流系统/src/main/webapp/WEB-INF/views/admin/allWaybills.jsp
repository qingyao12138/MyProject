<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>所有运单管理 - 无人机货物运送系统</title>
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
            max-width: 1400px;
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
            gap: 10px;
        }

        .page-title i {
            color: #3b82f6;
            font-size: 26px;
        }
        /* 提示信息 */
        .msg-box {
            margin-bottom: 16px;
            padding: 14px 20px;
            border-radius: 16px;
            font-size: 14px;
            font-weight: 500;
            display: flex;
            align-items: center;
            gap: 10px;
            border: 1px solid;
        }

        .success {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            border-color: rgba(76, 175, 80, 0.2);
        }

        .error {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            border-color: rgba(233, 30, 99, 0.2);
        }
        /* 搜索筛选区域 */
        .search-box {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            padding: 24px 28px;
            border-radius: 24px;
            margin-bottom: 24px;
            width: 100%;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .search-box form {
            display: flex;
            align-items: center;
            gap: 16px;
            flex-wrap: wrap;
        }

        .search-box select, .search-box input {
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            background: rgba(255, 255, 255, 0.9);
            transition: all 0.2s;
        }

        .search-box select:focus, .search-box input:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .price-input {
            width: 120px !important;
        }

        .search-box button {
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
            white-space: nowrap;
        }

        .waybill-table td {
            padding: 16px 12px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
            font-size: 14px;
            color: #1d1d1f;
            vertical-align: middle;
            text-align: center;
        }

        .waybill-table tr {
            transition: all 0.2s ease;
        }

        .waybill-table tr:hover {
            background-color: rgba(245, 245, 247, 0.8);
        }
        /* 状态标签样式 */
        .status-tag {
            display: inline-block;
            padding: 6px 14px;
            border-radius: 30px;
            font-size: 13px;
            font-weight: 500;
        }

        .status-0 { background: rgba(59, 130, 246, 0.15); color: #3b82f6; }
        .status-1, .status-2 { background: rgba(76, 175, 80, 0.15); color: #4caf50; }
        .status-3 { background: rgba(76, 175, 80, 0.15); color: #4caf50; }
        .status-4 { background: rgba(158, 158, 158, 0.15); color: #9e9e9e; }
        .status-5 { background: rgba(244, 67, 54, 0.15); color: #f44336; }
        .status-9 { background: rgba(120, 130, 140, 0.15); color: #789; }

        /* 加急标签样式 */
        .urgent-tag {
            display: inline-block;
            padding: 4px 12px;
            border-radius: 20px;
            font-size: 12px;
            font-weight: 500;
            background: rgba(255, 192, 203, 0.6);
            color: #e91e63;
            margin-left: 8px;
            border: 1px solid rgba(233, 30, 99, 0.2);
        }
        /* 价格高亮 */
        .price {
            color: #4caf50;
            font-weight: 600;
        }

        /* 操作按钮样式 */
        .btn {
            display: inline-block;
            padding: 8px 16px;
            border-radius: 36px;
            font-size: 13px;
            font-weight: 500;
            text-decoration: none;
            transition: all 0.2s;
            margin: 0 4px;
            color: white;
            border: none;
        }

        .btn-success {
            background: linear-gradient(135deg, #4caf50 0%, #66bb6a 100%);
            box-shadow: 0 2px 8px rgba(76, 175, 80, 0.2);
        }

        .btn-danger {
            background: linear-gradient(135deg, #ef4444 0%, #f87171 100%);
            box-shadow: 0 2px 8px rgba(239, 68, 68, 0.2);
        }

        .btn-edit {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .btn-trace {
            background: linear-gradient(135deg, #8bc34a 0%, #9ccc65 100%);
            box-shadow: 0 2px 8px rgba(139, 195, 74, 0.2);
        }

        .btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
        }

        /* 空数据提示 */
        .empty-tip {
            text-align: center;
            padding: 60px 20px;
            color: #86868b;
            font-size: 15px;
        }

        .empty-tip i {
            font-size: 48px;
            margin-bottom: 16px;
            display: block;
            color: #a1a1a6;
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
<div class="container">
    <div class="page-title">
        <i class="fas fa-file-invoice"></i> 运单管理系统 - 所有运单
    </div>

    <!-- 提示信息 -->
    <c:if test="${not empty successMsg}">
        <div class="msg-box success">
            <i class="fas fa-check-circle"></i> ${successMsg}
        </div>
    </c:if>
    <c:if test="${not empty msg}">
        <div class="msg-box error">
            <i class="fas fa-exclamation-circle"></i> ${msg}
        </div>
    </c:if>

    <!-- 搜索筛选区域 -->
    <div class="search-box">
        <form action="${pageContext.request.contextPath}/admin/allWaybills" method="get">
            <!-- 状态筛选 -->
            <select name="status" id="status">
                <option value="">全部状态</option>
                <option value="0" <c:if test="${selectedStatus == 0}">selected</c:if>>待审核</option>
                <option value="1" <c:if test="${selectedStatus == 1}">selected</c:if>>运送中</option>
                <option value="3" <c:if test="${selectedStatus == 3}">selected</c:if>>已完成</option>
                <option value="4" <c:if test="${selectedStatus == 4}">selected</c:if>>已取消</option>
                <option value="5" <c:if test="${selectedStatus == 5}">selected</c:if>>拒绝</option>
            </select>

            <!-- 模糊搜索 -->
            <input type="text" name="keyword" placeholder="用户名/地址/无人机编号" value="${keyword}">

            <!-- 价格区间筛选 -->
            <input type="number" step="0.01" name="minPrice" placeholder="最低价格" value="${minPrice}" class="price-input">
            <span style="color: #666;">-</span>
            <input type="number" step="0.01" name="maxPrice" placeholder="最高价格" value="${maxPrice}" class="price-input">

            <button type="submit" class="btn-search">
                <i class="fas fa-search"></i> 搜索
            </button>
            <button type="button" class="btn-reset" onclick="window.location.href='${pageContext.request.contextPath}/admin/allWaybills'">
                <i class="fas fa-redo"></i> 重置
            </button>
        </form>
    </div>

    <!-- 运单列表 -->
    <table class="waybill-table">
        <tr>
            <th>运单ID</th>
            <th>用户名</th>
            <th>商品名称</th>
            <th>商品重量(kg)</th>
            <th>起始地址</th>
            <th>目的地址</th>
            <th>预估价格(元)</th>
            <th>无人机编号</th>
            <th>运单状态</th>
            <th>创建时间</th>
            <th>操作</th>
        </tr>
        <c:forEach items="${waybills}" var="waybill">
            <tr>
                <td>${waybill.id}</td>
                <td>${waybill.username}</td>
                <td>${waybill.goodsName}</td>
                <td>${waybill.goodsWeight}</td>
                <td>${waybill.startAddress}</td>
                <td>${waybill.endAddress}</td>
                <td class="price">${waybill.estimatedPrice}</td>
                <td>${waybill.droneCode == null ? '<span style="color:#999;">未分配</span>' : waybill.droneCode}</td>
                <td>
                    <!-- 状态映射 -->
                    <c:choose>
                        <c:when test="${waybill.status == 0}">
                            <span class="status-tag status-0"><i class="fas fa-clock"></i> 待审核</span>
                            <c:if test="${waybill.isUrgent == 1}">
                                <span class="urgent-tag"><i class="fas fa-eye"></i> 加急</span>
                            </c:if>
                        </c:when>
                        <c:when test="${waybill.status == 1 }">
                            <span class="status-tag status-2"><i class="fas fa-truck"></i> 运送中</span>
                            <c:if test="${waybill.isUrgent == 1}">
                                <span class="urgent-tag"><i class="fas fa-eye"></i> 加急</span>
                            </c:if>
                        </c:when>
                        <c:when test="${waybill.status == 3}">
                            <span class="status-tag status-3"><i class="fas fa-check-circle"></i> 已完成</span>
                            <c:if test="${waybill.isUrgent == 1}">
                                <span class="urgent-tag"><i class="fas fa-eye"></i> 加急</span>
                            </c:if>
                        </c:when>
                        <c:when test="${waybill.status == 4}">
                            <span class="status-tag status-4"><i class="fas fa-times-circle"></i> 已取消</span>
                            <c:if test="${waybill.isUrgent == 1}">
                                <span class="urgent-tag"><i class="fas fa-eye"></i> 加急</span>
                            </c:if>
                        </c:when>
                        <c:when test="${waybill.status == 5}">
                            <span class="status-tag status-5"><i class="fas fa-exclamation-triangle"></i> 拒绝</span>
                            <c:if test="${waybill.isUrgent == 1}">
                                <span class="urgent-tag"><i class="fas fa-eye"></i> 加急</span>
                            </c:if>
                        </c:when>
                        <c:otherwise>
                            <span class="status-tag status-9"><i class="fas fa-question-circle"></i> 未知状态</span>
                            <c:if test="${waybill.isUrgent == 1}">
                                <span class="urgent-tag"><i class="fas fa-eye"></i> 加急</span>
                            </c:if>
                        </c:otherwise>
                    </c:choose>
                </td>
                <td>${waybill.createTime}</td>
                <td>
                    <!-- 仅待审核的运单可审核 -->
                    <c:if test="${waybill.status == 0}">
                        <a href="${pageContext.request.contextPath}/admin/auditWaybill/${waybill.id}/1" class="btn btn-success">
                            <i class="fas fa-check"></i> 审核通过
                        </a>
                        <a href="${pageContext.request.contextPath}/admin/auditWaybill/${waybill.id}/0" class="btn btn-danger">
                            <i class="fas fa-times"></i> 审核拒绝
                        </a>
                    </c:if>
                    <!-- 仅运送中的运单可查看物流信息 -->
                    <c:if test="${waybill.status == 1}">
                        <a href="${pageContext.request.contextPath}/admin/waybillTrace/${waybill.id}" class="btn btn-trace">
                            <i class="fas fa-map-marker-alt"></i> 查看物流信息
                        </a>
                    </c:if>
                    <!-- 所有状态都可编辑 -->
                    <a href="${pageContext.request.contextPath}/admin/toEditWaybill/${waybill.id}" class="btn btn-edit">
                        <i class="fas fa-edit"></i> 编辑
                    </a>
                </td>
            </tr>
        </c:forEach>
        <c:if test="${empty waybills}">
            <tr>
                <td colspan="11" class="empty-tip">
                    <i class="fas fa-info-circle"></i> 暂无运单数据
                </td>
            </tr>
        </c:if>
    </table>

</div>
</body>
</html>