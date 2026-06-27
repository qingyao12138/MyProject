<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%
    // 禁止浏览器缓存
    response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
    response.setHeader("Pragma", "no-cache");
    response.setHeader("Expires", "0");
%>
<html>
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>添加管理员 - 无人机货物运送系统</title>
    <!-- 统一图标库 -->
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css">
    <!-- 引入高德地图公共库 -->
    <script src="${pageContext.request.contextPath}/js/amap-common.js"></script>
    
    <script type="text/javascript">
        window._AMapSecurityConfig = {
            securityJsCode: '${amap_security_code}'
        };
    </script>
    <script type="text/javascript" src="https://webapi.amap.com/maps?v=${amap_api_version}&key=${amap_api_key}&plugin=AMap.Geocoder,AMap.Geolocation,AMap.DistrictSearch"></script>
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
        }

        /* 统一噪点背景 */
        body::before, body::after {
            content: "";
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            pointer-events: none;
            z-index: 0;
        }

        body::before {
            background-image: radial-gradient(circle at 25% 40%, rgba(0, 0, 0, 0.02) 1px, transparent 1px),
            radial-gradient(circle at 75% 85%, rgba(0, 0, 0, 0.015) 1px, transparent 1px);
            background-size: 40px 40px, 35px 35px;
        }

        body::after {
            background-image: radial-gradient(circle, rgba(0, 0, 0, 0.008) 0.8px, transparent 0.8px);
            background-size: 22px 22px;
        }

        .header, .container {
            position: relative;
            z-index: 1;
        }

        /* 统一顶部导航 - 蓝色渐变 */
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
        .logo {
            font-size: 18px;
            font-weight: 600;
            color: white;
        }
        .logo i {
            margin-right: 8px;
            font-size: 20px;
        }
        .back-nav {
            color: rgba(255, 255, 255, 0.95);
            text-decoration: none;
            padding: 6px 16px;
            border-radius: 30px;
            transition: all 0.2s;
            font-size: 14px;
            background: rgba(255, 255, 255, 0.2);
        }
        .back-nav:hover {
            background: rgba(255, 255, 255, 0.3);
            color: white;
        }

        /* 统一容器样式 */
        .container {
            max-width: 700px;
            margin: 32px auto;
            background: rgba(255, 255, 255, 0.92);
            backdrop-filter: blur(2px);
            border-radius: 24px;
            padding: 40px;
            border: 1px solid rgba(233, 233, 239, 0.6);
        }

        /* 统一标题 */
        .page-title {
            font-size: 22px;
            color: #1d1d1f;
            margin-bottom: 32px;
            font-weight: 600;
            display: flex;
            align-items: center;
            justify-content: center;
            padding-bottom: 20px;
            border-bottom: 1px solid rgba(240, 240, 242, 0.8);
        }
        .page-title i {
            color: #3b82f6;
            margin-right: 12px;
            font-size: 24px;
        }

        /* 统一表单样式 */
        .form-group {
            margin-bottom: 26px;
        }
        .form-group label {
            display: block;
            margin-bottom: 10px;
            color: #1d1d1f;
            font-size: 15px;
            font-weight: 600;
        }
        .form-control {
            width: 100%;
            padding: 14px 18px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            border-radius: 14px;
            font-size: 15px;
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

        /* 统一按钮 */
        .btn-submit {
            width: 100%;
            padding: 16px;
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            border-radius: 36px;
            font-size: 16px;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
            margin-top: 12px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
        }
        .btn-submit:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        /* 统一返回按钮 */
        .back-btn {
            display: inline-block;
            margin-top: 24px;
            padding: 14px 26px;
            background: rgba(245, 245, 247, 0.9);
            color: #6c6c70;
            text-decoration: none;
            border-radius: 36px;
            font-size: 15px;
            font-weight: 500;
            transition: all 0.2s;
            border: 1px solid rgba(233, 233, 239, 0.6);
            text-align: center;
        }
        .back-btn:hover {
            background: rgba(233, 233, 239, 0.9);
            color: #1d1d1f;
            transform: translateY(-2px);
        }

        /* 统一提示框 */
        .alert {
            padding: 18px 20px;
            border-radius: 16px;
            margin-bottom: 28px;
            text-align: center;
            font-weight: 500;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
            border: 1px solid;
            animation: slideDown 0.3s ease-out;
        }
        @keyframes slideDown {
            from { opacity: 0; transform: translateY(-10px); }
            to { opacity: 1; transform: translateY(0); }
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

        /* 地址选择区域 */
        .address-group {
            display: flex;
            gap: 10px;
            align-items: center;
            flex-wrap: wrap;
        }
        .address-select {
            min-width: 110px;
            flex-shrink: 0;
        }
        .address-detail {
            flex: 1;
            min-width: 200px;
        }
        .location-btn {
            background: linear-gradient(135deg, #3b82f6 0%, #60a5fa 100%);
            color: white;
            border: none;
            padding: 12px 18px;
            border-radius: 36px;
            cursor: pointer;
            font-size: 14px;
            font-weight: 500;
            transition: all 0.2s;
            display: flex;
            align-items: center;
            gap: 6px;
            box-shadow: 0 2px 8px rgba(59, 130, 246, 0.2);
            white-space: nowrap;
        }
        .location-btn:hover {
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(59, 130, 246, 0.3);
            background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
        }

        /* 地图容器 */
        .map-container {
            width: 100%;
            height: 320px;
            border-radius: 16px;
            margin-top: 14px;
            border: 1px solid rgba(240, 240, 242, 0.8);
            overflow: hidden;
        }

        /* 提示框 */
        .tip-box {
            background: rgba(59, 130, 246, 0.1);
            border-left: 3px solid #3b82f6;
            border-radius: 12px;
            padding: 14px 16px;
            margin: 18px 0;
            display: flex;
            align-items: center;
            gap: 10px;
        }
        .tip-box i {
            color: #3b82f6;
            font-size: 16px;
        }
        .tip-box span {
            font-size: 14px;
            color: #1d1d1f;
        }

        /* 隐藏域 */
        .hidden-input {
            display: none;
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

<!-- 主体内容 -->
<div class="container">
    <div class="page-title">
        <i class="fas fa-user-plus"></i> 添加管理员
    </div>

    <!-- 提示信息 -->
    <c:if test="${not empty successMsg}">
        <div class="alert alert-success">
            <i class="fas fa-check-circle"></i>
            <span>${successMsg}</span>
        </div>
    </c:if>
    <c:if test="${not empty msg}">
        <div class="alert alert-danger">
            <i class="fas fa-exclamation-circle"></i>
            <span>${msg}</span>
        </div>
    </c:if>

    <!-- 表单 -->
    <form action="${pageContext.request.contextPath}/admin/addAdmin" method="post" id="addAdminForm">
        <div class="form-group">
            <label for="username">用户名</label>
            <input type="text" id="username" name="username" class="form-control" required placeholder="请输入管理员用户名">
        </div>

        <div class="form-group">
            <label for="password">密码</label>
            <input type="password" id="password" name="password" class="form-control" required placeholder="请输入登录密码">
        </div>

        <div class="form-group">
            <label for="phone">手机号</label>
            <input type="text" id="phone" name="phone" class="form-control" placeholder="请输入管理员手机号">
        </div>

        <div class="form-group">
            <label for="address"><i class="fas fa-map-marker-alt"></i> 所在地址</label>
            <div class="address-group">
                <select id="province" class="form-control address-select" onchange="loadCity()">
                    <option value="">省份</option>
                </select>
                <select id="city" class="form-control address-select" onchange="loadDistrict()">
                    <option value="">城市</option>
                </select>
                <select id="district" class="form-control address-select">
                    <option value="">区县</option>
                </select>
                <input type="text" id="addressDetail" name="addressDetail" class="form-control address-detail" placeholder="详细地址（街道、门牌号）">
                <button type="button" class="location-btn" onclick="getCurrentLocation()">
                    <i class="fas fa-location-arrow"></i> 定位
                </button>
            </div>
            <div id="mapContainer" class="map-container"></div>
            <div class="tip-box">
                <i class="fas fa-info-circle"></i>
                <span>点击定位可自动获取当前位置，或在地图上点击选择位置</span>
            </div>
            <input type="hidden" id="fullAddress" name="address">
            <input type="hidden" id="lngLat" name="lngLat">
            <input type="hidden" id="adcode" name="adcode">
        </div>

        <button type="submit" class="btn-submit">
            <i class="fas fa-plus-circle"></i> 确认添加
        </button>
    </form>

    <a href="${pageContext.request.contextPath}/admin/index" class="back-btn">
        <i class="fas fa-arrow-left"></i> 返回管理首页
    </a>
</div>

<!-- JavaScript 代码 完全不变 -->
<script>
    // 地图和地理编码对象
    let map = null;
    let geolocation = null;
    let geocoder = null;
    let marker = null;
    let isMapInitialized = false;

    function initMap() {
        console.log('🗺️ 初始化地图...');
        map = new AMap.Map('mapContainer', {
            zoom: 13,
            center: [108.7051, 34.3416],
            viewMode: '2D'
            // 不设置 mapStyle，使用高德默认鲜艳色调
        });

        geocoder = new AMap.Geocoder({ city: '' });
        geolocation = new AMap.Geolocation({
            enableHighAccuracy: true,
            timeout: 10000,
            buttonPosition: 'RB',
            buttonOffset: new AMap.Pixel(10, 20),
            zoomToAccuracy: true
        });

        map.on('click', function(e) {
            const lnglat = e.lnglat;
            setMarker(lnglat);
            getAddressByLngLat(lnglat);
        });

        isMapInitialized = true;
        console.log('✅ 地图初始化完成');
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

    function setMarker(lnglat) {
        if (marker) {
            marker.setPosition(lnglat);
        } else {
            // 使用绿色定位标点
            marker = new AMap.Marker({
                position: lnglat,
                map: map,
                draggable: true,
                content: createGreenMarkerContent(),
                offset: new AMap.Pixel(-16, -16)
            });
            marker.on('dragend', function(e) {
                getAddressByLngLat(e.lnglat);
            });
        }
    }

    function getAddressByLngLat(lnglat) {
        console.log('🏠 开始解析地址:', lnglat);
        geocoder.getAddress(lnglat, function(status, result) {
            if (status === 'complete' && result.regeocode) {
                const address = result.regeocode.formattedAddress;
                const addressComponent = result.regeocode.addressComponent;
                const province = addressComponent.province;
                const city = addressComponent.city;
                const district = addressComponent.district;

                if (province && selectByValue('province', province)) {
                    loadCity(function() {
                        if (city && selectByValue('city', city)) {
                            loadDistrict(function() {
                                if (district) selectByValue('district', district);
                            });
                        }
                    });
                }

                let detail = '';
                const fullAddr = result.regeocode.formattedAddress;
                const addrDistrict = addressComponent.district;
                if (addrDistrict && fullAddr.includes(addrDistrict)) {
                    const parts = fullAddr.split(addrDistrict);
                    if (parts.length > 1 && parts[1].trim()) detail = parts[1].trim();
                }
                if (!detail) detail = addressComponent.streetNumber || addressComponent.street || addressComponent.township || '';
                document.getElementById('addressDetail').value = detail;

                document.getElementById('fullAddress').value = address;
                document.getElementById('lngLat').value = lnglat.lng + ',' + lnglat.lat;
                document.getElementById('adcode').value = addressComponent.adcode;
            }
        });
    }

    function selectByValue(selectIdParam, valueParam) {
        if (!valueParam) return false;
        const selectElement = document.getElementById(selectIdParam);
        for (let i = 0; i < selectElement.options.length; i++) {
            if (selectElement.options[i].text === valueParam) {
                selectElement.selectedIndex = i;
                return true;
            }
        }
        return false;
    }

    function getCurrentLocation() {
        if (!isMapInitialized) { alert('地图正在初始化，请稍后'); return; }
        const btn = event.target.closest('button');
        const originalText = btn.innerHTML;
        btn.innerHTML = '<i class="fas fa-spinner fa-spin"></i> 定位中...';
        btn.disabled = true;

        geolocation.getCurrentPosition(function(status, result) {
            if (status === 'complete') {
                const lnglat = new AMap.LngLat(result.position.lng, result.position.lat);
                map.setCenter(lnglat);
                setMarker(lnglat);
                getAddressByLngLat(lnglat);
            } else {
                alert('定位失败：' + (result.message || '请检查定位权限'));
            }
            btn.innerHTML = originalText;
            btn.disabled = false;
        });
    }

    function loadProvince() {
        const district = new AMap.DistrictSearch({ level: 'country', subdistrict: 1 });
        district.search('中国', function(status, result) {
            if (status === 'complete') {
                const provinceSelect = document.getElementById('province');
                result.districtList[0].districtList.forEach(d => {
                    const opt = document.createElement('option');
                    opt.value = d.adcode; opt.text = d.name;
                    provinceSelect.appendChild(opt);
                });
            }
        });
    }

    function loadCity(callback) {
        const provinceSelect = document.getElementById('province');
        const citySelect = document.getElementById('city');
        const districtSelect = document.getElementById('district');
        citySelect.innerHTML = '<option value="">城市</option>';
        districtSelect.innerHTML = '<option value="">区县</option>';

        const selected = provinceSelect.options[provinceSelect.selectedIndex];
        if (selected.value) {
            const ds = new AMap.DistrictSearch({ level: 'province', subdistrict: 1 });
            ds.search(selected.text, function(status, result) {
                if (status === 'complete') {
                    result.districtList[0].districtList.forEach(d => {
                        const opt = document.createElement('option');
                        opt.value = d.adcode; opt.text = d.name;
                        citySelect.appendChild(opt);
                    });
                    if (callback) callback();
                }
            });
        } else if (callback) callback();
    }

    function loadDistrict(callback) {
        const citySelect = document.getElementById('city');
        const districtSelect = document.getElementById('district');
        districtSelect.innerHTML = '<option value="">区县</option>';
        const selected = citySelect.options[citySelect.selectedIndex];

        if (selected.value) {
            const ds = new AMap.DistrictSearch({ level: 'city', subdistrict: 1 });
            ds.search(selected.text, function(status, result) {
                if (status === 'complete') {
                    result.districtList[0].districtList.forEach(d => {
                        const opt = document.createElement('option');
                        opt.value = d.adcode; opt.text = d.name;
                        districtSelect.appendChild(opt);
                    });
                    if (callback) callback();
                }
            });
        } else if (callback) callback();
    }

    document.getElementById('addAdminForm').addEventListener('submit', function(e) {
        const province = document.getElementById('province').value;
        const city = document.getElementById('city').value;
        const district = document.getElementById('district').value;
        const addressDetail = document.getElementById('addressDetail').value;

        if (!province || !city || !district) {
            alert('请选择完整的省市区信息');
            e.preventDefault(); return false;
        }
        if (!addressDetail) {
            alert('请填写详细地址');
            e.preventDefault(); return false;
        }

        const p = document.getElementById('province').options[document.getElementById('province').selectedIndex].text;
        const c = document.getElementById('city').options[document.getElementById('city').selectedIndex].text;
        const d = document.getElementById('district').options[document.getElementById('district').selectedIndex].text;
        const full = p + c + d + addressDetail;
        document.getElementById('fullAddress').value = full;

        if (!confirm('确认添加管理员？\n地址：' + full)) {
            e.preventDefault(); return false;
        }
    });

    window.addEventListener('load', function() {
        setTimeout(function() {
            if (typeof AMap !== 'undefined') {
                initMap();
                loadProvince();
            } else alert('地图加载失败，请刷新');
        }, 1000);
    });
</script>
</body>
</html>