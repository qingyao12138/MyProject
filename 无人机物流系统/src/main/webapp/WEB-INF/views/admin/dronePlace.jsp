<%--
  Created by IntelliJ IDEA.
  User: 王嘉怡
  Date: 2026/3/21
  Time: 16:13
  To change this template use File | Settings | File Templates.
--%>
<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>无人机飞行轨迹 - 无人机货物运送系统</title>
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            background: #f5f5f7;
            min-height: 100vh;
            margin: 0;
            padding: 0;
            position: relative;
            padding-top: 68px; /* 为固定导航栏留出空间 */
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
            gap: 10px;
        }

        .page-title i {
            color: #3b82f6;
            font-size: 26px;
        }
        
        /* 轨迹统计信息 */
        .trace-stats {
            display: grid;
            grid-template-columns: repeat(4, 1fr);
            gap: 20px;
            margin-bottom: 24px;
        }
        
        .stat-card {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 16px;
            padding: 20px;
            text-align: center;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }
        
        .stat-value {
            font-size: 28px;
            font-weight: 600;
            color: #3b82f6;
            margin-bottom: 8px;
        }
        
        .stat-label {
            font-size: 13px;
            color: #86868b;
        }
        
        .trace-list {
            max-height: 300px;
            overflow-y: auto;
            margin-top: 24px;
        }
        
        .trace-item {
            display: flex;
            justify-content: space-between;
            align-items: center;
            padding: 12px 16px;
            background: rgba(245, 245, 247, 0.5);
            border-radius: 8px;
            margin-bottom: 8px;
            font-size: 13px;
        }
        
        .trace-item:hover {
            background: rgba(245, 245, 247, 0.8);
        }
        
        .trace-time {
            color: #1d1d1f;
            font-weight: 500;
        }
        
        .trace-coords {
            color: #666;
            font-family: monospace;
        }
        
        .trace-address {
            color: #999;
            font-size: 12px;
        }
        
        .no-trace {
            text-align: center;
            padding: 40px;
            color: #999;
        }
        
        .no-trace i {
            font-size: 48px;
            margin-bottom: 16px;
            color: #ddd;
        }

        .drone-id-info {
            margin-top: 8px;
            font-size: 14px;
            color: #6c6c70;
        }
        .drone-id-info span {
            color: #3b82f6;
            font-weight: 600;
        }

        /* 地图容器 */
        .map-container {
            height: 600px;
            border-radius: 24px;
            overflow: hidden;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
            margin-bottom: 24px;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
        }

        /* 信息面板 */
        .info-panel {
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 32px;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .info-grid {
            display: grid;
            grid-template-columns: repeat(2, 1fr);
            gap: 28px;
            margin-bottom: 32px;
        }

        .info-item {
            display: flex;
            flex-direction: column;
        }

        .info-label {
            font-size: 14px;
            color: #6c6c70;
            margin-bottom: 10px;
            display: flex;
            align-items: center;
            font-weight: 500;
        }

        .info-label i {
            color: #3b82f6;
            margin-right: 8px;
            font-size: 16px;
        }

        .info-value {
            font-size: 15px;
            color: #1d1d1f;
            font-weight: 500;
            padding: 14px 18px;
            background: rgba(245, 245, 247, 0.5);
            border-radius: 12px;
            border: 1px solid rgba(240, 240, 242, 0.6);
            transition: all 0.2s;
        }

        .info-value:hover {
            background: rgba(245, 245, 247, 0.8);
            border-color: rgba(59, 130, 246, 0.3);
        }
        /* 状态样式 */
        .status-normal { color: #10b981; font-weight: 600; }
        .status-error { color: #ef4444; font-weight: 600; }
        .status-loading { color: #3b82f6; font-weight: 600; }

        /* 按钮组 */
        .btn-group {
            display: flex;
            gap: 16px;
            align-items: center;
        }

        /* 刷新按钮 */
        .refresh-btn {
            padding: 12px 24px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            cursor: pointer;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }

        .refresh-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        .refresh-btn i {
            margin-right: 8px;
        }
        /* 返回按钮样式 */
        .back-btn {
            display: inline-block;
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
    <!-- 引入高德地图公共库 -->
    <script src="${pageContext.request.contextPath}/js/amap-common.js"></script>
    
    <script type="text/javascript">
        window._AMapSecurityConfig = {
            securityJsCode: '${amap_security_code}'
        };
    </script>
    <script type="text/javascript" src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}&callback=initMap"></script>
</head>
<body>
<%@ include file="/WEB-INF/views/common/header.jsp" %>

<div class="container">
    <div class="page-title">
        <i class="fa fa-route"></i> 无人机飞行轨迹
    </div>
    <div class="drone-id-info">
        无人机 ID: <span id="droneId">${droneId}</span>
    </div>
    
    <!-- 轨迹统计信息 -->
    <div class="trace-stats">
        <div class="stat-card">
            <div class="stat-value" id="traceCount">-</div>
            <div class="stat-label">轨迹点数</div>
        </div>
        <div class="stat-card">
            <div class="stat-value" id="traceDistance">-</div>
            <div class="stat-label">飞行距离 (km)</div>
        </div>
        <div class="stat-card">
            <div class="stat-value" id="traceDuration">-</div>
            <div class="stat-label">飞行时长</div>
        </div>
        <div class="stat-card">
            <div class="stat-value" id="traceAvgSpeed">-</div>
            <div class="stat-label">平均速度 (km/h)</div>
        </div>
    </div>

    <!-- 地图容器 -->
    <div class="map-container" id="map" style="height: 500px;"></div>

    <!-- 信息面板 -->
    <div class="info-panel">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px;">
            <h3 style="font-size: 18px; font-weight: 600;">
                <i class="fa fa-list-alt" style="color: #3b82f6; margin-right: 8px;"></i>
                轨迹详情
            </h3>
            <button class="refresh-btn" onclick="refreshTrace()">
                <i class="fa fa-refresh"></i> 刷新轨迹
            </button>
        </div>
        
        <div id="traceList" class="trace-list">
            <div class="no-trace">
                <i class="fa fa-spinner fa-spin"></i>
                <p>加载轨迹数据中...</p>
            </div>
        </div>

        <div style="margin-top: 24px; padding-top: 24px; border-top: 1px solid rgba(233, 233, 239, 0.6);">
            <a href="${pageContext.request.contextPath}/admin/allDrones" class="back-btn">
                <i class="fa fa-arrow-left"></i> 返回无人机管理
            </a>
        </div>
    </div>
</div>

<!-- 使用高德地图API -->
<script type="text/javascript">
    let map;
    let marker;
    let tracePolyline; // 轨迹线
    let allTraces = []; // 存储所有轨迹点
    let droneId = document.getElementById('droneId').textContent;
    let contextPath = '${pageContext.request.contextPath}';
    
    console.log('上下文路径:', contextPath);
    console.log('无人机ID:', droneId);

    // 初始化地图
    function initMap() {
        // 创建2D地图实例
        map = new AMap.Map('map', {
            zoom: 14,
            center: [108.7051, 34.3416], // 咸阳市中心
            viewMode: '2D' // 使用2D视图
            // 不设置 mapStyle，使用高德默认鲜艳色调
        });

        // 添加地图控件
        AMap.plugin(['AMap.ToolBar', 'AMap.Scale'], function() {
            map.addControl(new AMap.ToolBar({
                position: 'RB'
            }));
            map.addControl(new AMap.Scale());
        });
        
        console.log('✅ 2D地图初始化完成');
        
        // 加载历史轨迹
        loadDroneTrace();
    }
    
    // 加载无人机历史轨迹
    function loadDroneTrace() {
        console.log('🛤️ 开始加载历史轨迹...');
        
        fetch(contextPath + '/admin/api/droneTrace/' + droneId + '?limit=200')
            .then(response => response.json())
            .then(data => {
                if (data.success && data.data && data.data.length > 0) {
                    console.log('✅ 获取到', data.data.length, '条轨迹记录');
                    allTraces = data.data;
                    drawTraceLine(data.data);
                    updateTraceStats(data.data);
                    renderTraceList(data.data);
                } else {
                    console.log('⚠️ 暂无轨迹数据:', data.message);
                    showNoTrace();
                }
            })
            .catch(error => {
                console.error('❌ 加载轨迹失败:', error);
                showNoTrace();
            });
    }
    
    // 绘制轨迹线
    function drawTraceLine(traces) {
        // 按时间顺序排列（从旧到新）
        const sortedTraces = [...traces].reverse();
        
        // 构建路径点数组
        const path = sortedTraces.map(trace => {
            return [trace.longitude, trace.latitude];
        });
        
        // 如果已存在轨迹线，先清除
        if (tracePolyline) {
            map.remove(tracePolyline);
        }
        
        // 创建新的轨迹线
        tracePolyline = new AMap.Polyline({
            map: map,
            path: path,
            strokeColor: '#3b82f6',
            strokeWeight: 5,
            strokeOpacity: 0.8,
            strokeStyle: 'solid',
            showDir: true, // 显示方向箭头
            lineJoin: 'round',
            lineCap: 'round'
        });
        
        console.log('✅ 轨迹线已绘制，共', path.length, '个点');
        
        // 添加起点和终点标记
        if (path.length > 0) {
            addStartEndMarkers(sortedTraces);
            
            // 调整地图视野以适应轨迹
            map.setFitView([tracePolyline]);
        }
    }
    
    // 创建绿色定位标点（带白色边框和定位图标）
    function createGreenMarkerContent() {
        return '<div style="' +
            'background: #07c160;' +
            'border: 3px solid white;' +
            'border-radius: 50%;' +
            'width: 32px;' +
            'height: 32px;' +
            'box-shadow: 0 2px 8px rgba(0,0,0,0.3);' +
            'display: flex;' +
            'align-items: center;' +
            'justify-content: center;' +
            '"><i class="fa fa-map-marker" style="color: white; font-size: 18px;"></i></div>';
    }
    
    // 添加起点和终点标记（使用绿色定位标点）
    function addStartEndMarkers(traces) {
        if (traces.length === 0) return;
        
        const startPoint = traces[0];
        const endPoint = traces[traces.length - 1];
        
        // 起点标记（绿色）
        const startMarker = new AMap.Marker({
            map: map,
            position: [startPoint.longitude, startPoint.latitude],
            content: createGreenMarkerContent(),
            offset: new AMap.Pixel(-16, -16),
            title: '起点 - ' + (startPoint.createTime || '')
        });
        
        // 终点标记（绿色）
        const endMarker = new AMap.Marker({
            map: map,
            position: [endPoint.longitude, endPoint.latitude],
            content: createGreenMarkerContent(),
            offset: new AMap.Pixel(-16, -16),
            title: '终点 - ' + (endPoint.createTime || '')
        });
    }
    
    // 更新轨迹统计信息
    function updateTraceStats(traces) {
        if (traces.length === 0) return;
        
        // 轨迹点数
        document.getElementById('traceCount').textContent = traces.length;
        
        // 计算总距离
        let totalDistance = 0;
        for (let i = 1; i < traces.length; i++) {
            const p1 = new AMap.LngLat(traces[i-1].longitude, traces[i-1].latitude);
            const p2 = new AMap.LngLat(traces[i].longitude, traces[i].latitude);
            totalDistance += p1.distance(p2);
        }
        const distanceKm = (totalDistance / 1000).toFixed(2);
        document.getElementById('traceDistance').textContent = distanceKm;
        
        // 计算飞行时长
        if (traces.length > 1) {
            const startTime = new Date(traces[0].createTime);
            const endTime = new Date(traces[traces.length - 1].createTime);
            const durationMs = endTime - startTime;
            const durationMin = Math.floor(durationMs / 60000);
            const hours = Math.floor(durationMin / 60);
            const mins = durationMin % 60;
            document.getElementById('traceDuration').textContent = 
                hours > 0 ? `${hours}h${mins}m` : `${mins}分钟`;
            
            // 计算平均速度
            const durationHours = durationMs / 3600000;
            const avgSpeed = durationHours > 0 ? (distanceKm / durationHours).toFixed(1) : 0;
            document.getElementById('traceAvgSpeed').textContent = avgSpeed;
        }
    }
    
    // 渲染轨迹列表
    function renderTraceList(traces) {
        const traceList = document.getElementById('traceList');
        const sortedTraces = [...traces].reverse(); // 从新到旧显示
        
        let html = '';
        sortedTraces.forEach((trace, index) => {
            const time = trace.createTime ? new Date(trace.createTime).toLocaleString() : '-';
            const coords = `${trace.longitude.toFixed(6)}, ${trace.latitude.toFixed(6)}`;
            const address = trace.address || '未知位置';
            
            html += '<div class="trace-item">' +
                '<div>' +
                    '<div class="trace-time">' + (index === 0 ? '🔴 终点' : index === sortedTraces.length - 1 ? '🟢 起点' : '⚪') + ' ' + time + '</div>' +
                    '<div class="trace-address">' + address + '</div>' +
                '</div>' +
                '<div class="trace-coords">' + coords + '</div>' +
            '</div>';
        });
        
        traceList.innerHTML = html;
    }
    
    // 显示无轨迹提示
    function showNoTrace() {
        const traceList = document.getElementById('traceList');
        traceList.innerHTML = '<div class="no-trace">' +
            '<i class="fa fa-map-o"></i>' +
            '<p>暂无轨迹数据</p>' +
            '<p style="font-size: 12px; margin-top: 8px;">该无人机还没有飞行记录</p>' +
        '</div>';
        
        document.getElementById('traceCount').textContent = '0';
        document.getElementById('traceDistance').textContent = '0';
        document.getElementById('traceDuration').textContent = '-';
        document.getElementById('traceAvgSpeed').textContent = '-';
    }
    
    // 刷新轨迹
    function refreshTrace() {
        console.log('🔄 刷新轨迹数据...');
        loadDroneTrace();
    }

    // 页面加载完成后初始化
    // 注意：地图已通过 script 标签的 callback 参数自动初始化
</script>
</body>
</html>