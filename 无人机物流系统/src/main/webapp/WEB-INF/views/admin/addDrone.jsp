<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>添加无人机 - 无人机货物运送系统</title>
    <!-- 引入字体图标 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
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

        /* 容器 */
        .container {
            width: 750px;
            margin: 32px auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 40px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }
        /* 标题样式 */
        .page-title {
            font-size: 20px;
            color: #1d1d1f;
            margin-bottom: 32px;
            font-weight: 600;
            display: flex;
            align-items: center;
            justify-content: center;
            padding-bottom: 16px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }

        .page-title i {
            color: #3b82f6;
            margin-right: 10px;
            font-size: 24px;
        }
        /* 表单样式优化 */
        .form-group {
            margin-bottom: 24px;
            display: flex;
            align-items: center;
        }

        .form-group label {
            flex: 0 0 140px;
            margin-right: 15px;
            color: #1d1d1f;
            font-size: 14px;
            font-weight: 600;
            text-align: right;
        }

        .form-control {
            flex: 1;
            min-width: 0;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            color: #1d1d1f;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.9);
        }

        .form-control:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }
        /* 按钮组样式 */
        .btn-group {
            display: flex;
            justify-content: center;
            margin-top: 32px;
            padding-top: 24px;
            border-top: 1px solid rgba(240, 240, 242, 0.8);
        }

        /* 按钮样式 */
        .btn-submit {
            padding: 16px 48px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .btn-submit:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .btn-back {
            padding: 12px 30px;
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
            border: none;
            border-radius: 36px;
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            text-decoration: none;
            display: inline-block;
            text-align: center;
            border: 2px solid rgba(233, 233, 239, 0.6);
        }

        .btn-back:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
            transform: translateY(-2px);
        }
        /* 提示信息样式优化 */
        .alert {
            margin: 0 auto 20px;
            padding: 15px 20px;
            border-radius: 16px;
            font-size: 14px;
            animation: slideDown 0.3s ease-out;
            max-width: 600px;
            text-align: center;
            font-weight: 500;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
            border: 1px solid;
        }

        .alert-success {
            color: #4caf50;
            background: rgba(232, 245, 236, 0.6);
            border-color: rgba(76, 175, 80, 0.2);
        }

        .alert-danger {
            color: #e91e63;
            background: rgba(252, 228, 236, 0.6);
            border-color: rgba(233, 30, 99, 0.2);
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
        /* 分割线 */
        hr {
            border: none;
            border-top: 1px solid #e0e0e0;
            margin: 25px 0;
        }
        /* 信息框样式 */
        .info-box {
            background: rgba(59, 130, 246, 0.1);
            padding: 15px;
            border-radius: 16px;
            margin-bottom: 20px;
            border: 1px solid rgba(59, 130, 246, 0.2);
        }

        .info-box h4 {
            margin-top: 0;
            color: #3b82f6;
            font-size: 14px;
            font-weight: 600;
        }
        /* 状态下拉框样式优化 */
        select.form-control {
            appearance: none;
            background-image: url("data:image/svg+xml;charset=UTF-8,%3csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%233b82f6' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3e%3cpolyline points='6 9 12 15 18 9'%3e%3c/polyline%3e%3c/svg%3e");
            background-repeat: no-repeat;
            background-position: right 15px center;
            background-size: 16px;
            padding-right: 40px;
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
    <a href="${pageContext.request.contextPath}/admin/allDrones" class="back-nav">
        <i class="fas fa-arrow-left"></i> 返回列表
    </a>
</div>

<!-- 主体内容 -->
<div class="container">
    <div class="page-title">
        <i class="fas fa-plus-circle"></i> 添加无人机
    </div>

    <!-- 提示信息 - 移到页面顶部居中 -->
    <c:if test="${not empty msg}">
        <div class="alert alert-danger" id="errorAlert">
            <i class="fa fa-exclamation-triangle"></i> ${msg}
        </div>
        <c:remove var="msg" scope="session" />
        <script>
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
    <c:if test="${not empty successMsg}">
        <div class="alert alert-success" id="successAlert">
            <i class="fa fa-check-circle"></i> ${successMsg}
        </div>
        <c:remove var="successMsg" scope="session" />
        <script>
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


    <!-- 表单 -->
    <form action="${pageContext.request.contextPath}/admin/addDrone" method="post">
        <div class="form-group">
            <label for="droneCode">无人机编号：</label>
            <input type="text" id="droneCode" name="droneCode" class="form-control" required>
        </div>

        <div class="form-group">
            <label for="typeConfigId">无人机类型：</label>
            <select id="typeConfigId" name="typeConfigId" class="form-control" required onchange="loadTypeConfig()">
                <option value="">请选择类型</option>
                <c:forEach var="config" items="${typeConfigs}">
                    <option value="${config.id}"
                            data-type-name="${config.typeName}"
                            data-min-load="${config.minLoad}"
                            data-max-load="${config.maxLoad}"
                            data-max-distance="${config.maxDistance}"
                            data-min-duration="${config.minDuration}"
                            data-max-duration="${config.maxDuration}"
                            data-min-speed="${config.minSpeed}"
                            data-max-speed="${config.maxSpeed}"
                            data-obstacle="${config.obstacleLevel}">
                            ${config.icon} ${config.typeName} (${config.minLoad}-${config.maxLoad}kg, ${config.maxDistance}km)
                    </option>
                </c:forEach>
            </select>
        </div>


        <div class="form-group">
            <label for="status">状态：</label>
            <select id="status" name="status" class="form-control" required>
                <option value="0">空闲</option>
                <option value="1">忙碌</option>
                <option value="2">故障</option>
                <option value="3">维护</option>
            </select>
        </div>
        <div class="form-group">
            <label for="remainingPower">剩余电量 (%)：</label>
            <input type="number" min="0" max="100" id="remainingPower" name="remainingPower" class="form-control" required>
        </div>

        <hr>
        <div style="background: #e0f7fa; padding: 15px; border-radius: 8px; margin-bottom: 20px;">
            <h4 style="margin-top: 0; color: #00838f; font-size: 14px;">
                <i class="fa fa-info-circle"></i> 类型参数（自动匹配）
            </h4>
            <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 10px; font-size: 13px;">
                <div>
                    <strong>载重范围：</strong><span id="loadRange">-</span>
                </div>
                <div>
                    <strong>飞行距离：</strong><span id="distanceRange">-</span>
                </div>
                <div>
                    <strong>续航时间：</strong><span id="durationRange">-</span>
                </div>
                <div>
                    <strong>飞行速度：</strong><span id="speedRange">-</span>
                </div>
                <div style="grid-column: 1 / -1;">
                    <strong>避障等级：</strong><span id="obstacleLevel">-</span>
                </div>
            </div>
        </div>

        <div class="btn-group">
            <button type="submit" class="btn-submit">
                <i class="fa fa-check-circle"></i> 提交
            </button>
        </div>
    </form>
</div>

</body>
</body>
<script>
    // 加载类型配置参数
    function loadTypeConfig() {
        const select = document.getElementById('typeConfigId');
        const selectedOption = select.options[select.selectedIndex];

        if (!selectedOption.value) {
            // 未选择类型，清空显示
            document.getElementById('loadRange').textContent = '-';
            document.getElementById('distanceRange').textContent = '-';
            document.getElementById('durationRange').textContent = '-';
            document.getElementById('speedRange').textContent = '-';
            document.getElementById('obstacleLevel').textContent = '-';
            return;
        }

        // 从 option 的 data 属性中获取参数
        const minLoad = selectedOption.getAttribute('data-min-load');
        const maxLoad = selectedOption.getAttribute('data-max-load');
        const maxDistance = selectedOption.getAttribute('data-max-distance');
        const minDuration = selectedOption.getAttribute('data-min-duration');
        const maxDuration = selectedOption.getAttribute('data-max-duration');
        const minSpeed = selectedOption.getAttribute('data-min-speed');
        const maxSpeed = selectedOption.getAttribute('data-max-speed');
        const obstacle = selectedOption.getAttribute('data-obstacle');

        // 更新显示
        document.getElementById('loadRange').textContent = minLoad + '-' + maxLoad + ' kg';
        document.getElementById('distanceRange').textContent = '0-' + maxDistance + ' km';
        document.getElementById('durationRange').textContent = minDuration + '-' + maxDuration + ' 分';
        document.getElementById('speedRange').textContent = minSpeed + '-' + maxSpeed + ' km/h';
        document.getElementById('obstacleLevel').textContent = obstacle;
    }

    // 页面加载时自动执行一次，初始化显示
    window.addEventListener('DOMContentLoaded', function() {
        loadTypeConfig();
    });
</script>


</html>
