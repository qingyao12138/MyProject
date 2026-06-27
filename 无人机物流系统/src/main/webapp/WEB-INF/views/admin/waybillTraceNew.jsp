<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%
    response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
    response.setHeader("Pragma", "no-cache");
    response.setDateHeader("Expires", 0);
%>
<html>
<head>
    <title>运单轨迹监控 V3.0</title>
    <script src="https://webapi.amap.com/maps?v=2.0&key=${amap_api_key}"></script>
    <style>
        * {margin: 0; padding: 0; box-sizing: border-box;}
        body {font-family: "Microsoft YaHei"; background: #f5f5f5;}
        .header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 20px 30px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.2);
        }
        .header h2 {
            font-weight: 600;
            font-size: 20px;
        }
        .home-btn {
            display: inline-flex;
            align-items: center;
            gap: 8px;
            padding: 10px 20px;
            background: rgba(255, 255, 255, 0.2);
            color: white;
            text-decoration: none;
            border-radius: 8px;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.3s;
            border: 1px solid rgba(255, 255, 255, 0.3);
        }
        .home-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            transform: translateY(-2px);
            box-shadow: 0 4px 8px rgba(0, 0, 0, 0.1);
        }
        .container {max-width: 1400px; margin: 20px auto; padding: 0 20px;}
        .map-box {background: white; border-radius: 12px; height: 600px; position: relative; overflow: hidden;}
        #mapContainer {width: 100%; height: 100%;}
        .info-panel {position: absolute; top: 20px; right: 20px; background: rgba(255,255,255,0.95); padding: 20px; border-radius: 8px; min-width: 300px; box-shadow: 0 4px 12px rgba(0,0,0,0.15);}
        .info-item {margin: 10px 0; display: flex; justify-content: space-between;}
        .label {color: #666; font-size: 14px;}
        .value {color: #333; font-weight: bold;}
        .status {padding: 6px 12px; border-radius: 20px; font-size: 13px; display: inline-block;}
        .status.normal {background: #e8f5e9; color: #2e7d32;}
        .status.danger {background: #ffebee; color: #c62828;}
    </style>
</head>
<body>
<div class="header">
    <h2>🚁 运单轨迹实时监控 V3.0</h2>
    <a href="${pageContext.request.contextPath}/admin/allWaybills" class="home-btn">
        <i class="fa fa-arrow-left"></i> 返回运单管理
    </a >
</div>

<div class="container">
    <div class="map-box">
        <div id="mapContainer"></div>
        <div class="info-panel">
            <h3 style="margin-bottom: 15px; color: #667eea;">📊 实时状态</h3>
            <div class="info-item">
                <span class="label">运单号:</span>
                <span class="value">${waybill.waybillCode}</span>
            </div>
            <div class="info-item">
                <span class="label">起点:</span>
                <span class="value" style="font-size: 12px;">${waybill.startAddress}</span>
            </div>
            <div class="info-item">
                <span class="label">终点:</span>
                <span class="value" style="font-size: 12px;">${waybill.endAddress}</span>
            </div>
            <div class="info-item">
                <span class="label">偏离状态:</span>
                <span id="devStatus" class="status normal">✓ 正常</span>
            </div>
            <div class="info-item">
                <span class="label">偏离距离:</span>
                <span class="value"><span id="devDist">0</span> 米</span>
            </div>
            <div class="info-item">
                <span class="label">当前位置:</span>
                <span class="value" id="curPos" style="font-size: 12px;">加载中...</span>
            </div>
        </div>
    </div>
</div>

<script src="https://cdn.bootcdn.net/ajax/libs/jquery/3.6.0/jquery.min.js"></script>
<script>
console.log('========================================');
console.log('=== V3.0 轨迹监控页面已加载 ===');
console.log('========================================');
console.log('时间:', new Date().toLocaleString());
console.log('运单ID:', ${waybill.id});
console.log('无人机ID:', ${waybill.droneId});

const droneId = ${waybill.droneId};
const startAddr = '${waybill.startAddress}';
const endAddr = '${waybill.endAddress}';

let map, routePoints = [], droneMarker;

// 初始化地图
map = new AMap.Map('mapContainer', {
    zoom: 13,
    center: [108.9398, 34.3416]
});
console.log('✅ 地图初始化完成');

// 地理编码
function geocode(addr, cb) {
    console.log('📍 编码地址:', addr);
    AMap.plugin('AMap.Geocoder', function() {
        const gc = new AMap.Geocoder({city: '全国'});
        gc.getLocation(addr, function(status, result) {
            if (status === 'complete' && result.geocodes.length > 0) {
                console.log('✅ 编码成功:', result.geocodes[0].location);
                cb(result.geocodes[0].location);
            } else {
                console.error('❌ 编码失败:', status);
                cb(null);
            }
        });
    });
}

// 规划路线
function planRoute(start, end) {
    console.log('🚗 开始规划路线...');
    AMap.plugin('AMap.Driving', function() {
        const driving = new AMap.Driving({
            map: map,
            policy: AMap.DrivingPolicy.LEAST_TIME
        });
        
        driving.search(start, end, function(status, result) {
            console.log('📋 路线结果:', status);
            if (status === 'complete' && result.routes.length > 0) {
                routePoints = result.routes[0].steps.reduce((arr, step) => arr.concat(step.path), []);
                console.log('✅ 路线规划成功，共', routePoints.length, '个点');
                
                // 添加起终点标记
                new AMap.Marker({position: start, label: {content: '起点', direction: 'top'}}).setMap(map);
                new AMap.Marker({position: end, label: {content: '终点', direction: 'top'}}).setMap(map);
                
                map.setFitView();
                startTracking();
            } else {
                console.error('❌ 路线规划失败');
            }
        });
    });
}

// 计算偏离
function calcDeviation(pos) {
    if (!routePoints.length) return 0;
    let min = Infinity;
    for (let i = 0; i < routePoints.length - 1; i++) {
        const d = pointToLine(pos, routePoints[i], routePoints[i+1]);
        if (d < min) min = d;
    }
    return min;
}

function pointToLine(p, a, b) {
    const x = p[0], y = p[1];
    const x1 = a[0], y1 = a[1];
    const x2 = b[0], y2 = b[1];
    const A = x - x1, B = y - y1;
    const C = x2 - x1, D = y2 - y1;
    const dot = A*C + B*D;
    const lenSq = C*C + D*D;
    let param = lenSq ? dot/lenSq : -1;
    let xx, yy;
    if (param < 0) { xx = x1; yy = y1; }
    else if (param > 1) { xx = x2; yy = y2; }
    else { xx = x1 + param*C; yy = y1 + param*D; }
    return Math.sqrt((x-xx)**2 + (y-yy)**2) * 111000;
}

// 追踪无人机
function startTracking() {
    fetchPosition();
    setInterval(fetchPosition, 10000);
}

function fetchPosition() {
    const url = '${pageContext.request.contextPath}/admin/api/dronePosition/' + droneId;
    console.log('📡 [V3.0] 请求:', url);
    
    $.get(url, function(res) {
        console.log('📥 响应:', res);
        if (res.success && res.data) {
            const d = res.data;
            const pos = [d.longitude, d.latitude];
            
            // 更新标记
            if (!droneMarker) {
                droneMarker = new AMap.Marker({
                    position: pos,
                    icon: new AMap.Icon({
                        size: new AMap.Size(36, 36),
                        image: 'data:image/svg+xml;base64,PHN2ZyB3aWR0aD0iMzYiIGhlaWdodD0iMzYiIHZpZXdCb3g9IjAgMCAzNiAzNiIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj48Y2lyY2xlIGN4PSIxOCIgY3k9IjE4IiByPSIxOCIgZmlsbD0iIzIxOTZGMyIvPjxwYXRoIGQ9Ik0xOCA2QzE0LjcgNiAxMiA4LjcgMTIgMTJjMCAyLjIgMS4yIDQuMiAzIDUuM0wxOCAyMmwzLTQuN2MxLjgtMS4xIDMtMy4xIDMtNS4zYzAtMy4zLTIuNy02LTYtNnoiIGZpbGw9IndoaXRlIi8+PC9zdmc+',
                        imageSize: new AMap.Size(36, 36)
                    })
                });
                map.add(droneMarker);
            } else {
                droneMarker.setPosition(pos);
            }
            
            // 计算偏离
            const dev = calcDeviation(pos);
            $('#devDist').text(Math.round(dev));
            $('#curPos').text(d.address || '未知');
            
            if (dev > 500) {
                $('#devStatus').removeClass('normal').addClass('danger').text('⚠ 偏离航线');
            } else {
                $('#devStatus').removeClass('danger').addClass('normal').text('✓ 正常');
            }
            
            console.log('✅ 位置更新:', pos, '偏离:', Math.round(dev), '米');
        }
    }).fail(function() {
        console.error('❌ 请求失败');
    });
}

// 启动
geocode(startAddr, function(start) {
    if (!start) return;
    geocode(endAddr, function(end) {
        if (!end) return;
        planRoute(start, end);
    });
});
</script>
</body>
</html>
