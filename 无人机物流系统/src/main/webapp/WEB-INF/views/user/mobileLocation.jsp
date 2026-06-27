<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
    <title>实时位置共享 - DRONE001</title>
    <style>
        * {
            margin: 0;
            padding: 0;
            box-sizing: border-box;
        }
        
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
            min-height: 100vh;
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            padding: 20px;
        }
        
        .container {
            background: white;
            border-radius: 20px;
            padding: 30px;
            width: 100%;
            max-width: 400px;
            box-shadow: 0 20px 60px rgba(0,0,0,0.3);
        }
        
        h2 {
            text-align: center;
            color: #333;
            margin-bottom: 10px;
            font-size: 24px;
        }
        
        .drone-info {
            text-align: center;
            color: #666;
            font-size: 14px;
            margin-bottom: 20px;
            padding: 10px;
            background: #f0f0f0;
            border-radius: 10px;
        }
        
        .status {
            padding: 15px;
            border-radius: 10px;
            margin-bottom: 20px;
            text-align: center;
            font-weight: 500;
        }
        
        .status.connected {
            background: #d4edda;
            color: #155724;
        }
        
        .status.disconnected {
            background: #f8d7da;
            color: #721c24;
        }
        
        .status.connecting {
            background: #fff3cd;
            color: #856404;
        }
        
        .info-box {
            background: #f8f9fa;
            padding: 15px;
            border-radius: 10px;
            margin-bottom: 15px;
        }
        
        .info-item {
            display: flex;
            justify-content: space-between;
            margin-bottom: 10px;
            font-size: 14px;
        }
        
        .info-label {
            color: #666;
            font-weight: 500;
        }
        
        .info-value {
            color: #333;
            font-weight: 600;
        }
        
        .btn {
            width: 100%;
            padding: 15px;
            border: none;
            border-radius: 10px;
            font-size: 16px;
            font-weight: 600;
            cursor: pointer;
            transition: all 0.3s;
            margin-bottom: 10px;
        }
        
        .btn-primary {
            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
            color: white;
        }
        
        .btn-primary:hover {
            transform: translateY(-2px);
            box-shadow: 0 5px 15px rgba(102, 126, 234, 0.4);
        }
        
        .btn-danger {
            background: linear-gradient(135deg, #f093fb 0%, #f5576c 100%);
            color: white;
        }
        
        .log-box {
            max-height: 200px;
            overflow-y: auto;
            background: #f8f9fa;
            padding: 10px;
            border-radius: 10px;
            font-size: 12px;
            margin-top: 15px;
        }
        
        .log-item {
            padding: 5px 0;
            border-bottom: 1px solid #e9ecef;
            color: #666;
        }
        
        .log-item:last-child {
            border-bottom: none;
        }
        
        .switch-container {
            margin-bottom: 20px;
        }
        
        .switch-label {
            display: flex;
            align-items: center;
            justify-content: space-between;
            padding: 15px;
            background: #f8f9fa;
            border-radius: 10px;
            cursor: pointer;
        }
        
        .switch {
            position: relative;
            width: 50px;
            height: 26px;
        }
        
        .switch input {
            opacity: 0;
            width: 0;
            height: 0;
        }
        
        .slider {
            position: absolute;
            cursor: pointer;
            top: 0;
            left: 0;
            right: 0;
            bottom: 0;
            background-color: #ccc;
            transition: .4s;
            border-radius: 26px;
        }
        
        .slider:before {
            position: absolute;
            content: "";
            height: 18px;
            width: 18px;
            left: 4px;
            bottom: 4px;
            background-color: white;
            transition: .4s;
            border-radius: 50%;
        }
        
        input:checked + .slider {
            background-color: #667eea;
        }
        
        input:checked + .slider:before {
            transform: translateX(24px);
        }
    </style>
</head>
<body>
    <div class="container">
        <h2>📍 实时位置共享</h2>
        
        <div class="drone-info">
            🚁 为无人机提供定位
        </div>
        
        <div class="info-box" style="margin-bottom: 20px;">
            <div class="info-item">
                <span class="info-label">选择无人机:</span>
                <select id="droneSelect" onchange="changeDrone()" style="flex: 1; padding: 8px; border-radius: 5px; border: 1px solid #ddd;">
                    <c:forEach items="${availableDrones}" var="drone">
                        <option value="${drone.id}" ${drone.id == droneId ? 'selected' : ''}>
                            ${drone.droneCode} (ID: ${drone.id})
                        </option>
                    </c:forEach>
                </select>
            </div>
        </div>
        
        <div id="statusBox" class="status disconnected">
            ❌ 未连接
        </div>
        
        <div class="switch-container">
            <label class="switch-label">
                <span>自动持续定位</span>
                <label class="switch">
                    <input type="checkbox" id="autoTrackSwitch" checked>
                    <span class="slider"></span>
                </label>
            </label>
        </div>
        
        <div class="info-box">
            <div class="info-item">
                <span class="info-label">经度:</span>
                <span class="info-value" id="longitude">-</span>
            </div>
            <div class="info-item">
                <span class="info-label">纬度:</span>
                <span class="info-value" id="latitude">-</span>
            </div>
            <div class="info-item">
                <span class="info-label">地址:</span>
                <span class="info-value" id="address">-</span>
            </div>
            <div class="info-item">
                <span class="info-label">更新时间:</span>
                <span class="info-value" id="updateTime">-</span>
            </div>
            <div class="info-item">
                <span class="info-label">定位精度:</span>
                <span class="info-value" id="accuracy" style="color: #667eea;">-</span>
            </div>
        </div>
        
        <button class="btn btn-primary" onclick="startLocation()">
            ▶️ 开始定位
        </button>
        
        <button class="btn btn-danger" onclick="stopLocation()">
            ⏹️ 停止定位
        </button>
        
        <div class="log-box" id="logBox">
            <div class="log-item">等待操作...</div>
        </div>
    </div>
    
    <script>
        var ws = null;
        var watchId = null;
        var currentDroneId = ${droneId};
        var serverUrl = "${pageContext.request.scheme}://${pageContext.request.serverName}:${pageContext.request.serverPort}${pageContext.request.contextPath}";
        
        addLog('系统初始化完成');
        addLog('当前无人机 ID: ' + currentDroneId);
        addLog('服务器地址: ' + serverUrl);
        
        function connectWebSocket() {
            // 如果已经连接，不再重复连接
            if (ws && ws.readyState === WebSocket.OPEN) {
                addLog('WebSocket 已连接，无需重复连接');
                return;
            }
            
            // 如果正在连接中，等待完成
            if (ws && ws.readyState === WebSocket.CONNECTING) {
                addLog('WebSocket 正在连接中...');
                return;
            }
            
            var wsProtocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
            var wsUrl = wsProtocol + '//' + window.location.host + '${pageContext.request.contextPath}/ws/location/' + currentDroneId;
            
            addLog('正在连接 WebSocket...');
            
            ws = new WebSocket(wsUrl);
            
            ws.onopen = function() {
                updateStatus('connected', '✅ 已连接');
                addLog('WebSocket 连接成功');
            };
            
            ws.onmessage = function(event) {
                var data = JSON.parse(event.data);
                addLog('收到消息: ' + data.type);
                
                if (data.type === 'connected') {
                    addLog('服务器响应: ' + data.message);
                } else if (data.type === 'locationAck') {
                    addLog('✅ ' + data.message);
                }
            };
            
            ws.onclose = function() {
                updateStatus('disconnected', '❌ 连接已断开');
                addLog('WebSocket 连接关闭');
            };
            
            ws.onerror = function(error) {
                updateStatus('disconnected', '❌ 连接错误');
                addLog('WebSocket 错误');
                console.error('WebSocket 错误:', error);
            };
        }
        
        function startLocation() {
            if (!navigator.geolocation) {
                alert('您的浏览器不支持地理定位');
                return;
            }
            
            if (!ws || ws.readyState !== WebSocket.OPEN) {
                addLog('WebSocket 未连接，正在连接...');
                connectWebSocket();
                // 等待连接成功后再定位
                var checkConnection = setInterval(function() {
                    if (ws && ws.readyState === WebSocket.OPEN) {
                        clearInterval(checkConnection);
                        startLocation();
                    }
                }, 500);
                return;
            }
            
            updateStatus('connecting', '⏳ 定位中...');
            addLog('开始获取位置...');
            
            var options = {
                enableHighAccuracy: true,
                timeout: 10000,
                maximumAge: 0
            };
            
            if (document.getElementById('autoTrackSwitch').checked) {
                watchId = navigator.geolocation.watchPosition(
                    successCallback,
                    errorCallback,
                    options
                );
                addLog('已开启持续定位模式');
            } else {
                navigator.geolocation.getCurrentPosition(
                    successCallback,
                    errorCallback,
                    options
                );
            }
        }
        
        function successCallback(position) {
            var longitude = position.coords.longitude;
            var latitude = position.coords.latitude;
            var accuracy = position.coords.accuracy;
            
            // 将 WGS84 坐标转换为 GCJ-02 坐标（高德坐标系）
            var gcjPosition = wgs84ToGcj02(longitude, latitude);
            var gcjLongitude = gcjPosition[0];
            var gcjLatitude = gcjPosition[1];
            
            document.getElementById('longitude').textContent = gcjLongitude.toFixed(6);
            document.getElementById('latitude').textContent = gcjLatitude.toFixed(6);
            document.getElementById('updateTime').textContent = new Date().toLocaleTimeString();
            
            // 显示定位精度
            var accuracyText = Math.round(accuracy) + '米';
            var accuracyColor = accuracy < 10 ? '#28a745' : accuracy < 50 ? '#ffc107' : '#dc3545';
            var accuracyElement = document.getElementById('accuracy');
            accuracyElement.textContent = accuracyText;
            accuracyElement.style.color = accuracyColor;
            
            addLog('位置获取成功 - 精度: ' + Math.round(accuracy) + '米');
            
            reverseGeocode(gcjLongitude, gcjLatitude, function(address) {
                document.getElementById('address').textContent = address || '未知';
                
                var locationData = {
                    type: 'location',
                    longitude: gcjLongitude,
                    latitude: gcjLatitude,
                    address: address,
                    timestamp: Date.now()
                };
                
                if (ws && ws.readyState === WebSocket.OPEN) {
                    ws.send(JSON.stringify(locationData));
                    var droneSelect = document.getElementById('droneSelect');
                    var droneCode = droneSelect.options[droneSelect.selectedIndex].text;
                    addLog('📤 位置已发送到服务器并更新到 ' + droneCode);
                    updateStatus('connected', '✅ 位置已同步到无人机');
                }
            });
        }
        
        function errorCallback(error) {
            var messages = {
                1: '权限被拒绝，请在浏览器设置中允许定位',
                2: '无法确定位置，请检查 GPS 或网络',
                3: '定位超时，请重试'
            };
            var msg = messages[error.code] || '未知错误';
            addLog('❌ 定位失败: ' + msg);
            updateStatus('disconnected', '❌ 定位失败');
        }
        
        function stopLocation() {
            if (watchId !== null) {
                navigator.geolocation.clearWatch(watchId);
                watchId = null;
                addLog('已停止持续定位');
            }
            updateStatus('disconnected', '⏹️ 已停止');
        }
        
        function reverseGeocode(lng, lat, callback) {
            var url = 'https://restapi.amap.com/v3/geocode/regeo?key=68895bf724b7fb3fa173aba3c3b48eaf&location=' + lng + ',' + lat;
            
            fetch(url)
                .then(response => response.json())
                .then(data => {
                    if (data.status === '1' && data.regeocode) {
                        callback(data.regeocode.formatted_address);
                    } else {
                        callback(null);
                    }
                })
                .catch(error => {
                    console.error('逆地理编码失败:', error);
                    callback(null);
                });
        }
        
        // WGS84 转 GCJ-02 坐标转换算法
        function wgs84ToGcj02(wgLon, wgLat) {
            var a = 6378245.0;
            var ee = 0.00669342162296594323;
            
            if (outOfChina(wgLon, wgLat)) {
                return [wgLon, wgLat];
            }
            
            var dLat = transformLat(wgLon - 105.0, wgLat - 35.0);
            var dLon = transformLon(wgLon - 105.0, wgLat - 35.0);
            var radLat = wgLat / 180.0 * Math.PI;
            var magic = Math.sin(radLat);
            magic = 1 - ee * magic * magic;
            var sqrtMagic = Math.sqrt(magic);
            dLat = (dLat * 180.0) / ((a * (1 - ee)) / (magic * sqrtMagic) * Math.PI);
            dLon = (dLon * 180.0) / (a / sqrtMagic * Math.cos(radLat) * Math.PI);
            
            var mgLat = wgLat + dLat;
            var mgLon = wgLon + dLon;
            
            return [mgLon, mgLat];
        }
        
        function transformLat(x, y) {
            var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x));
            ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0;
            ret += (20.0 * Math.sin(y * Math.PI) + 40.0 * Math.sin(y / 3.0 * Math.PI)) * 2.0 / 3.0;
            ret += (160.0 * Math.sin(y / 12.0 * Math.PI) + 320.0 * Math.sin(y * Math.PI / 30.0)) * 2.0 / 3.0;
            return ret;
        }
        
        function transformLon(x, y) {
            var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x));
            ret += (20.0 * Math.sin(6.0 * x * Math.PI) + 20.0 * Math.sin(2.0 * x * Math.PI)) * 2.0 / 3.0;
            ret += (20.0 * Math.sin(x * Math.PI) + 40.0 * Math.sin(x / 3.0 * Math.PI)) * 2.0 / 3.0;
            ret += (150.0 * Math.sin(x / 12.0 * Math.PI) + 300.0 * Math.sin(x / 30.0 * Math.PI)) * 2.0 / 3.0;
            return ret;
        }
        
        function outOfChina(lon, lat) {
            return (lon < 72.004 || lon > 137.8347) || (lat < 0.8293 || lat > 55.8271);
        }
        
        function updateStatus(className, text) {
            var statusBox = document.getElementById('statusBox');
            statusBox.className = 'status ' + className;
            statusBox.textContent = text;
        }
        
        function addLog(message) {
            var logBox = document.getElementById('logBox');
            var logItem = document.createElement('div');
            logItem.className = 'log-item';
            logItem.textContent = '[' + new Date().toLocaleTimeString() + '] ' + message;
            logBox.insertBefore(logItem, logBox.firstChild);
            
            if (logBox.children.length > 20) {
                logBox.removeChild(logBox.lastChild);
            }
        }
        
        // 切换无人机
        function changeDrone() {
            var droneSelect = document.getElementById('droneSelect');
            var newDroneId = droneSelect.value;
            
            addLog('🔄 切换到无人机 ID: ' + newDroneId);
            
            // 停止当前定位
            stopLocation();
            
            // 关闭当前 WebSocket 连接
            if (ws) {
                ws.close();
            }
            
            // 更新当前无人机 ID
            currentDroneId = newDroneId;
            
            // 重新连接 WebSocket
            setTimeout(function() {
                connectWebSocket();
                addLog('✅ 已切换到新无人机，请重新开始定位');
            }, 500);
        }
        
        window.onload = function() {
            connectWebSocket();
        };
        
        window.onbeforeunload = function() {
            stopLocation();
            if (ws) {
                ws.close();
            }
        };
    </script>
</body>
</html>
