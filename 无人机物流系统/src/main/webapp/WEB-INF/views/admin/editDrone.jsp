<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>编辑无人机 - 无人机货物运送系统</title>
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
            radial-gradient(circle at 75% 85%, rgba(0, 0, 0, 0.015) 1px, transparent 1px);
            background-size: 40px 40px, 35px 35px;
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

        .header, .container {
            position: relative;
            z-index: 1;
        }

        /* 顶部导航 - 蓝色渐变 */
        .header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 0 40px;
            height: 68px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            border-bottom: 1px solid rgba(255, 255, 255, 0.2);
            position: sticky;
            top: 0;
            z-index: 50;
        }
        .header h2 {
            font-weight: 600;
            font-size: 18px;
        }
        .container {
            width: 800px;
            margin: 32px auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 40px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .page-title {
            font-size: 20px;
            color: #1d1d1f;
            margin-bottom: 32px;
            font-weight: 600;
            display: flex;
            align-items: center;
            padding-bottom: 16px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }

        .page-title i {
            color: #3b82f6;
            margin-right: 10px;
            font-size: 24px;
        }
        .form-group {
            margin-bottom: 24px;
        }
        .form-label {
            display: block;
            margin-bottom: 10px;
            font-size: 14px;
            color: #1d1d1f;
            font-weight: 600;
        }

        .form-label i {
            color: #3b82f6;
            margin-right: 8px;
        }

        .form-control {
            width: 100%;
            padding: 12px 16px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 12px;
            font-size: 14px;
            transition: all 0.2s;
            background: rgba(255, 255, 255, 0.9);
        }

        .form-control:focus {
            outline: none;
            border-color: rgba(59, 130, 246, 0.4);
            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.1);
            background: white;
        }

        .form-control[readonly] {
            background: rgba(245, 245, 247, 0.5);
            cursor: not-allowed;
        }
        .btn-submit {
            display: inline-block;
            padding: 12px 30px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 14px;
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

        /* 返回按钮样式 */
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
        .alert {
            padding: 15px;
            border-radius: 16px;
            margin-bottom: 20px;
            text-align: center;
            animation: slideDown 0.3s ease-out;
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
    </style>
    <link rel="stylesheet" href="https://cdn.bootcdn.net/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css">
</head>
<body>
<div class="header">
    <h2><i class="fas fa-shield-alt"></i> 无人机货物运送系统 - 编辑无人机</h2>
</div>

<div class="container">
    <div class="page-title">
        <i class="fas fa-edit"></i> 编辑无人机信息
    </div>

    <c:if test="${not empty successMsg}">
        <div class="alert alert-success" id="successAlert">
            <i class="fa fa-check-circle"></i> ${successMsg}
        </div>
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


    <form action="${pageContext.request.contextPath}/admin/editDrone" method="post">
        <input type="hidden" name="id" value="${drone.id}">

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-id-card-o"></i> 无人机编号
            </label>
            <input type="text" class="form-control" name="droneCode" value="${drone.droneCode}" required>
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-tasks"></i> 状态
            </label>
            <select class="form-control" name="status" required>
                <option value="0" ${drone.status == 0 ? 'selected' : ''}>空闲</option>
                <option value="1" ${drone.status == 1 ? 'selected' : ''}>忙碌</option>
                <option value="2" ${drone.status == 2 ? 'selected' : ''}>故障</option>
                <option value="3" ${drone.status == 3 ? 'selected' : ''}>维护</option>
            </select>
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-battery-three-quarters"></i> 剩余电量 (%)
            </label>
            <input type="number" class="form-control" name="remainingPower" value="${drone.remainingPower}" min="0" max="100" required>
        </div>

        <div class="form-group">
            <label class="form-label">
                <i class="fa fa-cog"></i> 无人机类型
            </label>
            <select class="form-control" name="typeConfigId" required>
                <c:forEach items="${typeConfigs}" var="config">
                    <option value="${config.id}" ${drone.typeConfigId == config.id ? 'selected' : ''}>
                            ${config.typeName} (最大载重：${config.maxLoad}kg, 最大航程：${config.maxDistance}km)
                    </option>
                </c:forEach>
            </select>
        </div>

        <div class="form-group">
            <button type="submit" class="btn-submit">
                <i class="fa fa-save"></i> 保存修改
            </button>
            <a href="${pageContext.request.contextPath}/admin/allDrones" class="back-btn">
                <i class="fa fa-arrow-left"></i> 返回首页
            </a>
        </div>
    </form>
</div>
</body>
</html>
