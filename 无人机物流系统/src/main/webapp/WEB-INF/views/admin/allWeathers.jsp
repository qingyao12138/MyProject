<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<html>
<head>
    <title>天气监控</title>
    <%@ include file="/WEB-INF/views/common/header.jsp" %>
    <style>
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', sans-serif;
            color: #1d1d1f;
            background: #f5f5f7;
            min-height: 100vh;
            margin: 0;
            padding: 0;
            position: relative;
        }

        /* 所有主要内容在噪点之上 */
        .header, .container, .weather-plugin {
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

        /* 天气插件样式 */
        .weather-plugin {
            width: 100%;
            max-width: 1800px;
            margin: 0 auto;
            border-radius: 24px;
            box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            overflow: hidden;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        .weather-header {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            padding: 28px 40px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            border-bottom: 1px solid rgba(255, 255, 255, 0.2);
        }

        .weather-header h3 {
            margin: 0;
            font-size: 28px;
            font-weight: 600;
            display: flex;
            align-items: center;
            gap: 12px;
        }

        .weather-controls {
            display: flex;
            gap: 16px;
            align-items: center;
        }

        .location-btn, .search-btn, .refresh-btn {
            background: rgba(255, 255, 255, 0.2);
            color: white;
            border: 1px solid rgba(255, 255, 255, 0.3);
            padding: 12px 24px;
            border-radius: 36px;
            cursor: pointer;
            font-size: 16px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        .location-btn:hover, .search-btn:hover, .refresh-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            transform: translateY(-2px);
        }
        .city-search-box {
            display: none;
            margin-top: 24px;
            padding: 24px;
            background: rgba(255, 255, 255, 0.1);
            border-radius: 16px;
        }
        .city-search-box.show {
            display: block;
        }

        .city-input-group input {
            flex: 1;
            padding: 12px 18px;
            border: 1px solid rgba(255, 255, 255, 0.3);
            border-radius: 12px;
            font-size: 16px;
            background: rgba(255, 255, 255, 0.9);
        }

        .city-input-group input:focus {
            outline: none;
            border-color: white;
        }
        .refresh-btn {
            background: rgba(255, 255, 255, 0.2);
            color: white;
            border: 1px solid rgba(255, 255, 255, 0.3);
            padding: 12px 24px;
            border-radius: 6px;
            cursor: pointer;
            font-size: 16px;
            font-weight: 600;
            transition: all 0.3s;
        }
        .refresh-btn:hover {
            background: rgba(255, 255, 255, 0.3);
            transform: translateY(-2px);
        }
        .weather-body {
            padding: 40px;
        }

        .weather-summary {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
            gap: 28px;
            margin-bottom: 40px;
            padding-bottom: 32px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }

        .summary-item {
            text-align: center;
            padding: 36px;
            background: rgba(245, 245, 247, 0.5);
            border-radius: 24px;
            border: 1px solid rgba(240, 240, 242, 0.6);
        }

        .summary-item .value {
            font-size: 56px;
            font-weight: bold;
            margin: 16px 0;
            color: #3b82f6;
        }

        .summary-item .label {
            font-size: 18px;
            color: #6c6c70;
            font-weight: 500;
        }
        .weather-table {
            width: 100%;
            border-collapse: collapse;
            border-radius: 20px;
            overflow: hidden;
            background: white;
            box-shadow: 0 2px 12px rgba(0, 0, 0, 0.06);
        }

        .weather-table th,
        .weather-table td {
            border: 1px solid rgba(240, 240, 242, 0.6);
            padding: 24px 20px;
            text-align: center;
            font-size: 16px;
            transition: all 0.2s ease;
        }

        .weather-table th {
            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
            color: white;
            font-weight: 600;
            text-transform: uppercase;
            letter-spacing: 0.5px;
            font-size: 16px;
            padding: 26px 20px;
        }

        .weather-table tr {
            transition: all 0.2s ease;
        }

        .weather-table tr:hover {
            background: linear-gradient(90deg, rgba(102, 126, 234, 0.05) 0%, rgba(118, 75, 162, 0.05) 100%);
            transform: scale(1.005);
        }

        .weather-table tr:nth-child(even) {
            background: rgba(248, 249, 250, 0.5);
        }

        .status-success {
            color: #10b981;
            font-weight: 600;
            background: linear-gradient(135deg, #d1fae5 0%, #a7f3d0 100%);
            padding: 8px 20px;
            border-radius: 30px;
            box-shadow: 0 2px 8px rgba(16, 185, 129, 0.15);
        }

        .status-danger {
            color: #ef4444;
            font-weight: 600;
            background: linear-gradient(135deg, #fee2e2 0%, #fecaca 100%);
            padding: 8px 16px;
            border-radius: 30px;
            box-shadow: 0 2px 8px rgba(239, 68, 68, 0.15);
            white-space: nowrap;
            display: inline-block;
        }
        .loading {
            text-align: center;
            padding: 60px;
            color: #86868b;
            font-size: 16px;
        }

        .location-tip {
            text-align: center;
            padding: 12px;
            background: rgba(59, 130, 246, 0.1);
            color: #3b82f6;
            border-radius: 16px;
            margin-bottom: 15px;
            font-size: 15px;
            display: none;
            border: 1px solid rgba(59, 130, 246, 0.2);
        }
        .location-tip.show {
            display: block;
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
    <div class="weather-plugin">
        <div class="weather-header">
            <h3><i class="fas fa-cloud-sun"></i> 无人机配送天气监控</h3>
            <div class="weather-controls">
                <button class="search-btn" onclick="toggleCitySearch()">
                    <i class="fas fa-search"></i> 查询其他城市
                </button>
                <button class="refresh-btn" onclick="refreshWeather()">
                    <i class="fas fa-sync-alt"></i> 刷新天气数据
                </button>
            </div>
        </div>
        <!-- 城市搜索框 -->
        <div class="city-search-box" id="citySearchBox">
            <div class="city-input-group">
                <input type="text" id="cityInput" placeholder="请输入城市名称 (如：北京、上海)" onkeypress="if(event.keyCode===13) searchCityWeather()">
                <button class="search-btn" onclick="searchCityWeather()" style="background: rgba(255,255,255,0.3);">
                    搜索
                </button>
            </div>
        </div>
        <div class="weather-body" id="weatherContent">
            <!-- 加载中提示 -->
            <div class="loading" id="loadingTip">
                正在获取您当前位置的天气数据...
            </div>
            <!-- 天气数据内容 (JS 动态渲染) -->
        </div>
    </div>
</div>

<script src="https://cdn.bootcdn.net/ajax/libs/jquery/3.6.4/jquery.min.js"></script>
<!-- 引入高德地图公共库 -->
<script src="${pageContext.request.contextPath}/js/amap-common.js"></script>

<!-- 加载高德地图 JS API v2.0 -->
<script type="text/javascript">
    window._AMapSecurityConfig = {
        securityJsCode: '${amap_security_code}',
    }
</script>
<script type="text/javascript" src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}"></script>
<script>
    // 当前显示模式：'location' - 定位天气，'city' - 城市天气，'all' - 所有区域
    let currentMode = 'all';
    let currentLocation = null; // 存储当前位置 {longitude, latitude}

    // 判断是否可配送
    function canDeliver(weather, windLevel) {
        if (weather && ("雨".includes(weather) || "雪".includes(weather) || "雾".includes(weather))) {
            return false;
        }
        if (windLevel >= 6) {
            return false;
        }
        return true;
    }

    // 创建默认天气数据
    function createDefaultWeather(area) {
        return {
            area: area,
            weather: '晴',
            temperature: '20',
            humidity: '50',
            windDirection: '无持续风向',
            windLevel: 2,
            tips: '天气适宜配送',
            obstacleTips: '正常飞行，保持常规避障',
            canDeliver: true
        };
    }

    // 页面加载时自动获取当前位置并查询天气
    $(function() {
        autoLoadLocationWeather();
    });

    // 自动加载当前位置天气
    function autoLoadLocationWeather() {
        console.log('📍 开始自动获取当前位置天气...');

        // 检查浏览器是否支持地理定位
        if (!navigator.geolocation) {
            console.warn('浏览器不支持地理定位');
            $('#weatherContent').html('<div class="loading">您的浏览器不支持地理定位功能</div>');
            return;
        }

        // 获取当前位置
        navigator.geolocation.getCurrentPosition(
            function(position) {
                const longitude = position.coords.longitude;
                const latitude = position.coords.latitude;

                console.log('✅ 获取到当前位置:', longitude, latitude);
                currentLocation = { longitude, latitude };
                currentMode = 'location';

                // 查询当前位置附近的区县天气
                loadNearbyDistrictsWeather(longitude, latitude);
            },
            function(error) {
                console.warn('⚠️ 获取位置失败:', error);
                $('#weatherContent').html('<div class="loading">获取位置失败：' + error.message + '。请允许浏览器获取位置权限</div>');
            },
            {
                enableHighAccuracy: true,
                timeout: 10000,
                maximumAge: 300000
            }
        );
    }

    // 查询当前位置所在城市的天气
    function loadNearbyDistrictsWeather(longitude, latitude) {
        console.log('🔍 开始查询当前位置所在城市的天气...');

        // 使用高德逆地理编码获取当前位置所在的城市
        AMap.plugin('AMap.Geocoder', function() {
            const geocoder = new AMap.Geocoder({
                radius: 10000,
                extensions: 'all'
            });

            geocoder.getAddress([longitude, latitude], function(status, result) {
                if (status === 'complete' && result.regeocode) {
                    console.log('✅ 逆地理编码成功:', result.regeocode);

                    const addressComponent = result.regeocode.addressComponent;
                    const city = addressComponent.city;

                    console.log('📍 当前城市:', city);

                    // 获取该城市的所有区县
                    AMap.plugin('AMap.DistrictSearch', function() {
                        const districtSearch = new AMap.DistrictSearch({
                            level: 'city',
                            subdistrict: 1,
                            extensions: 'all'
                        });

                        districtSearch.search(city, function(status, result) {
                            if (status === 'complete') {
                                const cityDistricts = result.districtList[0].districtList;
                                console.log('📍 ' + city + ' 共有 ' + cityDistricts.length + ' 个区县');
                                console.log('📋 区县列表:', cityDistricts.map(d => d.name + '(' + d.adcode + ')').join(', '));

                                // 将所有区县 adcode 和名称传给后端批量查询
                                const districts = cityDistricts.map(d => ({ adcode: d.adcode, name: d.name }));
                                const adcodesJson = JSON.stringify(districts);
                                console.log('📡 正在调用后端批量查询接口:', adcodesJson);

                                $.ajax({
                                    url: '${pageContext.request.contextPath}/admin/api/weatherBatch',
                                    type: 'GET',
                                    data: { districts: encodeURIComponent(adcodesJson) },
                                    dataType: 'json',
                                    success: function(res) {
                                        if (res.code === 200 && res.data) {
                                            console.log('✅ 后端批量查询成功，共', res.data.length, '条数据');
                                            
                                            // 检查是否有真实数据
                                            if (res.data.length === 0) {
                                                console.error('❌ 所有区县天气查询均失败');
                                                $('#weatherContent').html('<div class="loading">网络故障：无法获取天气数据，请检查网络连接或高德 API Key 配置</div>');
                                            } else {
                                                renderWeatherData(res.data);
                                            }
                                        } else {
                                            console.warn('⚠️ 后端批量查询失败:', res.msg);
                                            $('#weatherContent').html('<div class="loading">查询失败：' + res.msg + '</div>');
                                        }
                                    },
                                    error: function(xhr, status, error) {
                                        console.error('❌ 后端请求失败:', status, error);
                                        $('#weatherContent').html('<div class="loading">网络请求失败，请检查连接</div>');
                                    }
                                });
                            } else {
                                console.warn('⚠️ 获取城市区县失败');
                                $('#weatherContent').html('<div class="loading">获取区县信息失败</div>');
                            }
                        });
                    });
                } else {
                    console.warn('⚠️ 逆地理编码失败');
                    $('#weatherContent').html('<div class="loading">获取位置信息失败，请检查定位权限</div>');
                }
            });
        });
    }

    // 查询指定区县的天气
    function queryDistrictsWeather(districts) {
        const weatherList = [];
        let loadedCount = 0;

        AMap.plugin('AMap.Weather', function() {
            const weather = new AMap.Weather();

            districts.forEach(function(district) {
                console.log('📍 正在查询 ' + district.name + ' 的天气...');

                weather.getLive(district.adcode, function(err, data) {
                    loadedCount++;

                    if (!err && data && data.weather) {
                        console.log('✅ ' + district.name + ' 天气查询成功:', data);

                        weatherList.push({
                            area: data.city || district.name,
                            weather: data.weather || '晴',
                            temperature: data.temperature || '20',
                            humidity: data.humidity || '50',
                            windDirection: data.windDirection || '无持续风向',
                            windLevel: data.windPower || 2,
                            tips: generateDeliveryTips(data.weather, data.windPower || 2),
                            obstacleTips: generateObstacleTips(
                                data.weather,
                                data.windPower || 2,
                                data.humidity || '50'
                            ),
                            canDeliver: canDeliver(data.weather, data.windPower || 2)
                        });
                    } else {
                        console.warn('⚠️ ' + district.name + ' 天气查询失败:', err, data);
                        weatherList.push(createDefaultWeather(district.name));
                    }

                    if (loadedCount === districts.length) {
                        console.log('✅ 所有区县天气数据加载完成，共', weatherList.length, '条');
                        renderWeatherData(weatherList);
                    }
                });
            });
        });
    }

    // 切换城市搜索框显示
    function toggleCitySearch() {
        $('#citySearchBox').toggleClass('show');
        if ($('#citySearchBox').hasClass('show')) {
            $('#cityInput').focus();
        }
    }

    // 获取定位附近天气
    function getLocationWeather() {
        console.log('开始获取定位天气...');

        // 显示定位提示
        $('#locationTip').addClass('show');
        $('#citySearchBox').removeClass('show');

        // 检查浏览器是否支持地理定位
        if (!navigator.geolocation) {
            console.error('浏览器不支持地理定位');
            $('#locationTip').removeClass('show');
            alert('您的浏览器不支持地理定位功能');
            return;
        }

        // 获取当前位置
        navigator.geolocation.getCurrentPosition(
            function(position) {
                const longitude = position.coords.longitude;
                const latitude = position.coords.latitude;

                console.log('获取到位置:', longitude, latitude);
                currentLocation = { longitude, latitude };
                currentMode = 'location';

                // 调用后端接口获取定位天气
                $.ajax({
                    url: "${pageContext.request.contextPath}/admin/api/weatherByLocation",
                    type: "GET",
                    data: {
                        longitude: longitude,
                        latitude: latitude
                    },
                    dataType: "json",
                    success: function(res) {
                        $('#locationTip').removeClass('show');
                        console.log("定位天气响应:", res);

                        if (res.code === 200 && res.data) {
                            // 将单个天气对象转换为数组
                            renderWeatherData([res.data]);
                        } else {
                            console.warn("定位天气数据获取失败:", res);
                            alert('获取定位天气失败：' + (res.msg || '未知错误'));
                            $('#weatherContent').html('<div class="loading">获取定位天气失败</div>');
                        }
                    },
                    error: function(xhr, status, error) {
                        $('#locationTip').removeClass('show');
                        console.error("定位天气请求失败:", status, error);
                        alert('获取定位天气失败，请重试');
                        $('#weatherContent').html('<div class="loading">获取定位天气失败</div>');
                    }
                });
            },
            function(error) {
                $('#locationTip').removeClass('show');
                console.error('获取位置失败:', error);

                let errorMsg = '无法获取您的位置';
                if (error.code === 1) {
                    errorMsg = '您已拒绝地理位置权限，请在浏览器设置中允许';
                } else if (error.code === 2) {
                    errorMsg = '无法确定位置，请检查 GPS 或网络';
                } else if (error.code === 3) {
                    errorMsg = '获取位置超时，请重试';
                }

                alert(errorMsg);
            },
            {
                enableHighAccuracy: true,  // 使用高精度定位
                timeout: 10000,            // 超时时间 10 秒
                maximumAge: 300000         // 使用 5 分钟内的缓存位置
            }
        );
    }

    // 生成配送提示
    function generateDeliveryTips(weather, windLevel) {
        if (weather && ("雨".includes(weather) || "雪".includes(weather))) {
            return "雨天路滑，注意飞行安全";
        }
        if (weather && "雾".includes(weather)) {
            return "大雾天气，能见度低，建议暂停配送";
        }
        if (windLevel >= 6) {
            return "大风天气，建议暂停配送";
        }
        if (windLevel >= 4) {
            return "风力较大，谨慎飞行";
        }
        return "天气适宜配送";
    }

    // 生成避障建议
    function generateObstacleTips(weather, windLevel, humidity) {
        if (weather && ("雨".includes(weather) || "雪".includes(weather))) {
            return "注意避让高空坠物，保持安全距离";
        }
        if (weather && "雾".includes(weather)) {
            return "能见度低，开启避障系统，降低飞行速度";
        }
        if (windLevel >= 6) {
            return "强风可能影响飞行稳定性，建议暂停配送";
        }
        if (parseInt(humidity) > 90) {
            return "高湿度环境，注意电子设备防水";
        }
        return "正常飞行，保持常规避障";
    }

    // 渲染天气数据
    function renderWeatherData(weatherList) {
        console.log("开始渲染天气数据，数据:", weatherList);

        try {
            // 统计可配送/不可配送数量
            let canDeliverCount = 0;
            let cannotDeliverCount = 0;
            weatherList.forEach(item => {
                console.log("处理区域:", item.area, "数据:", item);
                if (item.canDeliver) {
                    canDeliverCount++;
                } else {
                    cannotDeliverCount++;
                }
            });

            // 获取当前时间（解决 EL 表达式报错问题）
            const currentTime = new Date().toLocaleString();

            // 组装 HTML
            let html = `
            <div class="weather-summary">
                <div class="summary-item">
                    <div class="value">\${weatherList.length}</div>
                    <div class="label">监区域数</div>
                </div>
                <div class="summary-item">
                    <div class="value status-success">\${canDeliverCount}</div>
                    <div class="label">可配送区</div>
                </div>
                <div class="summary-item">
                    <div class="value status-danger">\${cannotDeliverCount}</div>
                    <div class="label">不可配送区</div>
                </div>
                <div class="summary-item">
                    <div class="value">\${currentTime}</div>
                    <div class="label">数据更新时间</div>
                </div>
            </div>
            <table class="weather-table">
                <tr>
                    <th>区域</th>
                    <th>天气状况</th>
                    <th>温度</th>
                    <th>湿度</th>
                    <th>风向</th>
                    <th>风力等级</th>
                    <th>配送状态</th>
                    <th>核心提示</th>
                    <th>避障建议</th>
                </tr>
            `;

            // 遍历天气数据
            weatherList.forEach(item => {
                const statusText = item.canDeliver ?
                    '<span class="status-success">可配送</span>' :
                    '<span class="status-danger">不可配送</span>';

                html += `
                <tr>
                    <td>\${item.area || ''}</td>
                    <td>\${item.weather || ''}</td>
                    <td>\${item.temperature || ''}°C</td>
                    <td>\${item.humidity || ''}%</td>
                    <td>\${item.windDirection || ''}</td>
                    <td>\${item.windLevel != null ? item.windLevel : 0}级</td>
                    <td>\${statusText}</td>
                    <td>\${item.tips || ''}</td>
                    <td>\${item.obstacleTips || ''}</td>
                </tr>
                `;
            });

            html += `</table>`;
            console.log("生成的 HTML:", html);

            // 渲染到页面
            $("#weatherContent").html(html);
            console.log("页面渲染完成");
        } catch (error) {
            console.error("渲染天气数据失败:", error);
            $("#weatherContent").html('<div class="loading">渲染失败：' + error.message + '</div>');
        }
    }

    // 搜索城市天气
    function searchCityWeather() {
        const city = $('#cityInput').val().trim();

        if (!city) {
            alert('请输入城市名称');
            return;
        }

        console.log('搜索城市天气:', city);
        $('#locationTip').removeClass('show');
        $('#citySearchBox').removeClass('show');

        // 显示加载提示
        $("#loadingTip").show();
        currentMode = 'city';

        // 检查高德地图 API 是否已加载
        if (typeof AMap === 'undefined') {
            console.error('高德地图 API 未加载');
            $("#loadingTip").hide();
            alert('高德地图正在加载，请稍后重试...');
            return;
        }

        // 使用高德 JS API 查询天气
        AMap.plugin("AMap.Weather", function () {
            var weather = new AMap.Weather();
            weather.getLive(city, function (err, data) {
                $("#loadingTip").hide();
                console.log("高德天气响应:", err, data);

                if (!err && data) {
                    console.log("天气数据:", data);

                    // 解析风力等级 (高德返回的可能是"3 级"格式)
                    let windLevel = 2; // 默认值
                    if (data.windPower != null) {
                        const windPowerStr = String(data.windPower);
                        // 提取数字部分
                        const match = windPowerStr.match(/\d+/);
                        if (match) {
                            windLevel = parseInt(match[0]);
                        }
                    }

                    // 转换为统一格式
                    const weatherData = {
                        area: data.city || city,
                        weather: data.weather || '晴',
                        temperature: String(data.temperature != null ? data.temperature : 20),
                        humidity: String(data.humidity != null ? data.humidity : 50),
                        windDirection: data.windDirection || '无持续风向',
                        windLevel: windLevel,
                        tips: generateDeliveryTips(data.weather, windLevel),
                        obstacleTips: generateObstacleTips(data.weather, windLevel, String(data.humidity != null ? data.humidity : 50)),
                        canDeliver: windLevel < 6 &&
                            !"雨".includes(data.weather || '') &&
                            !"雪".includes(data.weather || '') &&
                            !"雾".includes(data.weather || '')
                    };
                    renderWeatherData([weatherData]);
                } else {
                    console.warn("城市天气数据获取失败:", err);
                    alert('查询城市天气失败：' + (err || '未知错误'));
                    $('#weatherContent').html('<div class="loading">查询城市天气失败</div>');
                }
            });
        });
    }

    // 刷新天气数据
    function refreshWeather() {
        console.log('开始刷新天气数据，当前模式:', currentMode);

        // 隐藏城市搜索框
        $('#citySearchBox').removeClass('show');

        // 如果有当前位置，刷新当前位置的天气
        if (currentLocation) {
            console.log('🔄 刷新当前位置天气...');
            loadNearbyDistrictsWeather(currentLocation.longitude, currentLocation.latitude);
        } else {
            // 否则重新获取位置
            console.log('🔄 重新获取位置...');
            autoLoadLocationWeather();
        }
    }

    // 加载无人机类型信息
    function loadDroneTypes() {
        $.ajax({
            url: "${pageContext.request.contextPath}/admin/api/droneTypeInfo",
            type: "GET",
            dataType: "json",
            success: function(res) {
                if (res.code === 200 && res.data.length > 0) {
                    renderDroneTypes(res.data);
                } else {
                    $("#droneTypeContent").html('<div class="loading">暂无无人机类型数据</div>');
                }
            },
            error: function() {
                $("#droneTypeContent").html('<div class="loading">加载无人机类型失败</div>');
            }
        });
    }
    // 渲染无人机类型
    function renderDroneTypes(typeList) {
        let html = `
        <table class="weather-table">
            <tr>
                <th>无人机类型</th>
                <th>载重范围</th>
                <th>飞行距离</th>
                <th>续航时间</th>
                <th>飞行速度</th>
                <th>避障等级</th>
            </tr>
        `;

        typeList.forEach(item => {
            html += `
            <tr>
                <td><strong>\${item.type}</strong></td>
                <td>\${item.load}</td>
                <td>\${item.distance}</td>
                <td>\${item.duration}</td>
                <td>\${item.speed}</td>
                <td>\${item.obstacle}</td>
            </tr>
            `;
        });

        html += `</table>`;
        $("#droneTypeContent").html(html);
    }
</script>
<style>
    /* 无人机类型展示样式 */
    .drone-type-plugin {
        width: 100%;
        max-width: 800px;
        margin: 20px auto;
        border: 1px solid #e0e0e0;
        border-radius: 8px;
        box-shadow: 0 2px 8px rgba(0,0,0,0.1);
        background: #fff;
        overflow: hidden;
    }
    .drone-type-header {
        background: #00acc1;
        color: white;
        padding: 12px 20px;
    }
    .drone-type-header h3 {
        margin: 0;
        font-size: 16px;
    }
    .drone-type-body {
        padding: 20px;
    }
</style>
</body>
</html>