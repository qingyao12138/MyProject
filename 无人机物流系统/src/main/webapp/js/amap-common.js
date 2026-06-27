/**
 * 高德地图公共工具类
 * 统一地图初始化、地址解析、定位等常用功能
 */

// ==================== 全局配置 ====================
const AMapConfig = {
    securityCode: '${amap_security_code}',
    apiKey: '${amap_api_key}',
    version: '${amap_api_version}',
    defaultCenter: [108.7051, 34.3416], // 咸阳市中心
    defaultZoom: 13
};

// ==================== 地图初始化 ====================
/**
 * 初始化地图（统一配置）
 * @param {string} containerId - 地图容器ID
 * @param {object} options - 自定义配置选项
 * @returns {AMap.Map} 地图实例
 */
function initCommonMap(containerId, options = {}) {
    const defaultOptions = {
        zoom: AMapConfig.defaultZoom,
        center: AMapConfig.defaultCenter,
        viewMode: '2D'
        // 不设置 mapStyle，使用高德默认鲜艳色调
    };
    
    const finalOptions = { ...defaultOptions, ...options };
    
    console.log('🗺️ 初始化地图:', containerId);
    const map = new AMap.Map(containerId, finalOptions);
    
    // 添加基础控件
    if (options.showControls !== false) {
        AMap.plugin(['AMap.ToolBar', 'AMap.Scale'], function() {
            map.addControl(new AMap.ToolBar({
                position: 'RB'
            }));
            map.addControl(new AMap.Scale());
        });
    }
    
    console.log('✅ 地图初始化完成');
    return map;
}

// ==================== 地址解析工具 ====================
/**
 * 根据经纬度获取地址（逆地理编码）
 * @param {AMap.LngLat} lnglat - 经纬度对象
 * @param {function} callback - 回调函数 (address, addressComponent)
 */
function getAddressByLngLat(lnglat, callback) {
    console.log('🏠 开始解析地址:', lnglat);
    
    const geocoder = new AMap.Geocoder({ city: '' });
    geocoder.getAddress(lnglat, function(status, result) {
        if (status === 'complete' && result.regeocode) {
            const address = result.regeocode.formattedAddress;
            const addressComponent = result.regeocode.addressComponent;
            console.log('✅ 地址解析成功:', address);
            callback(address, addressComponent);
        } else {
            console.error('❌ 地址解析失败:', status);
            callback(null, null);
        }
    });
}

/**
 * 根据地址获取经纬度（地理编码）
 * @param {string} address - 地址字符串
 * @param {function} callback - 回调函数 (lnglat)
 */
function getLngLatByAddress(address, callback) {
    console.log('📍 开始地理编码:', address);
    
    const geocoder = new AMap.Geocoder({ city: '' });
    geocoder.getLocation(address, function(status, result) {
        if (status === 'complete' && result.geocodes.length) {
            const lnglat = result.geocodes[0].location;
            console.log('✅ 地理编码成功:', lnglat);
            callback(lnglat);
        } else {
            console.error('❌ 地理编码失败:', status);
            callback(null);
        }
    });
}

// ==================== 定位工具 ====================
/**
 * 获取当前位置（浏览器定位）
 * @param {function} successCallback - 成功回调 (lnglat)
 * @param {function} errorCallback - 失败回调 (error)
 */
function getCurrentPosition(successCallback, errorCallback) {
    console.log('📡 开始获取当前位置...');
    
    if (navigator.geolocation) {
        navigator.geolocation.getCurrentPosition(
            function(position) {
                const lng = position.coords.longitude;
                const lat = position.coords.latitude;
                const lnglat = new AMap.LngLat(lng, lat);
                console.log('✅ 定位成功:', lnglat);
                successCallback(lnglat);
            },
            function(error) {
                console.error('❌ 定位失败:', error);
                if (errorCallback) errorCallback(error);
            },
            {
                enableHighAccuracy: true,
                timeout: 10000,
                maximumAge: 0
            }
        );
    } else {
        console.error('❌ 浏览器不支持地理定位');
        if (errorCallback) errorCallback(new Error('浏览器不支持地理定位'));
    }
}

/**
 * 使用高德地图定位插件获取位置
 * @param {AMap.Map} map - 地图实例
 * @param {function} successCallback - 成功回调 (lnglat)
 * @param {function} errorCallback - 失败回调 (error)
 */
function getHighAccuracyPosition(map, successCallback, errorCallback) {
    console.log(' 使用高德定位插件...');
    
    const geolocation = new AMap.Geolocation({
        enableHighAccuracy: true,
        timeout: 10000,
        buttonPosition: 'RB',
        buttonOffset: new AMap.Pixel(10, 20),
        zoomToAccuracy: true
    });
    
    map.addControl(geolocation);
    
    geolocation.getCurrentPosition(function(status, result) {
        if (status === 'complete') {
            const lnglat = result.position;
            console.log('✅ 高德定位成功:', lnglat);
            successCallback(lnglat);
        } else {
            console.error('❌ 高德定位失败:', result);
            if (errorCallback) errorCallback(result);
        }
    });
}

// ==================== 标记工具 ====================
/**
 * 创建并添加标记
 * @param {AMap.Map} map - 地图实例
 * @param {AMap.LngLat} lnglat - 位置
 * @param {object} options - 标记选项
 * @returns {AMap.Marker} 标记实例
 */
function createMarker(map, lnglat, options = {}) {
    const defaultOptions = {
        position: lnglat,
        map: map,
        offset: new AMap.Pixel(-16, -32)
    };
    
    const finalOptions = { ...defaultOptions, ...options };
    const marker = new AMap.Marker(finalOptions);
    
    console.log('📍 标记已创建:', lnglat);
    return marker;
}

/**
 * 更新标记位置（平滑移动）
 * @param {AMap.Marker} marker - 标记实例
 * @param {AMap.LngLat} lnglat - 新位置
 * @param {number} duration - 动画时长（毫秒）
 */
function moveMarker(marker, lnglat, duration = 1000) {
    if (!marker) {
        console.error('❌ 标记不存在');
        return;
    }
    
    try {
        // 使用 setPosition（避免 MoveAnimation 插件依赖问题）
        marker.setPosition(lnglat);
        console.log('✅ 标记已更新:', lnglat);
    } catch (e) {
        console.error('❌ 标记移动失败:', e);
    }
}

// ==================== 轨迹工具 ====================
/**
 * 绘制轨迹线
 * @param {AMap.Map} map - 地图实例
 * @param {array} path - 路径点数组 [[lng, lat], ...]
 * @param {object} options - 线条选项
 * @returns {AMap.Polyline} 轨迹线实例
 */
function drawTraceLine(map, path, options = {}) {
    const defaultOptions = {
        map: map,
        path: path,
        strokeColor: '#3b82f6',
        strokeWeight: 5,
        strokeOpacity: 0.8,
        strokeStyle: 'solid',
        showDir: true,
        lineJoin: 'round',
        lineCap: 'round'
    };
    
    const finalOptions = { ...defaultOptions, ...options };
    const polyline = new AMap.Polyline(finalOptions);
    
    console.log('🛤️ 轨迹线已绘制，共', path.length, '个点');
    return polyline;
}

// ==================== 动态加载地图API ====================
/**
 * 动态加载高德地图API（异步）
 * @param {function} callback - 加载完成后的回调函数
 */
function loadAmapAPI(callback) {
    console.log('📦 加载高德地图API...');
    
    // 设置安全密钥
    window._AMapSecurityConfig = {
        securityJsCode: AMapConfig.securityCode
    };
    
    // 动态创建 script 标签
    const script = document.createElement('script');
    script.src = 'https://webapi.amap.com/maps?v=' + AMapConfig.version + 
                 '&key=' + AMapConfig.apiKey + 
                 '&callback=onAmapLoaded';
    
    // 定义全局回调
    window.onAmapLoaded = function() {
        console.log('✅ 高德地图API加载完成');
        if (callback) callback();
    };
    
    script.onerror = function() {
        console.error('❌ 高德地图API加载失败');
    };
    
    document.head.appendChild(script);
}

// ==================== 地址选择器工具 ====================
/**
 * 初始化省市区选择器
 * @param {string} provinceId - 省份选择器ID
 * @param {string} cityId - 城市选择器ID
 * @param {string} districtId - 区县选择器ID
 */
function initRegionSelector(provinceId, cityId, districtId) {
    console.log('🏛️ 初始化省市区选择器');
    
    const districtSearch = new AMap.DistrictSearch({
        extensions: 'all',
        subdistrict: 1
    });
    
    // 加载省份
    districtSearch.search('中国', function(status, result) {
        if (status === 'complete') {
            const provinces = result.districtList[0].districtList;
            const provinceSelect = document.getElementById(provinceId);
            
            provinces.forEach(function(province) {
                const option = document.createElement('option');
                option.value = province.adcode;
                option.text = province.name;
                provinceSelect.add(option);
            });
            
            console.log('✅ 省份加载完成，共', provinces.length, '个');
        }
    });
    
    // 绑定事件
    document.getElementById(provinceId).onchange = function() {
        loadCities(this.value, cityId, districtId, districtSearch);
    };
    
    document.getElementById(cityId).onchange = function() {
        loadDistricts(this.value, districtId, districtSearch);
    };
}

function loadCities(adcode, cityId, districtId, districtSearch) {
    const citySelect = document.getElementById(cityId);
    const districtSelect = document.getElementById(districtId);
    citySelect.innerHTML = '<option value="">城市</option>';
    districtSelect.innerHTML = '<option value="">区县</option>';
    
    if (!adcode) return;
    
    districtSearch.search(adcode, function(status, result) {
        if (status === 'complete') {
            const cities = result.districtList[0].districtList;
            cities.forEach(function(city) {
                const option = document.createElement('option');
                option.value = city.adcode;
                option.text = city.name;
                citySelect.add(option);
            });
            console.log('✅ 城市加载完成，共', cities.length, '个');
        }
    });
}

function loadDistricts(adcode, districtId, districtSearch) {
    const districtSelect = document.getElementById(districtId);
    districtSelect.innerHTML = '<option value="">区县</option>';
    
    if (!adcode) return;
    
    districtSearch.search(adcode, function(status, result) {
        if (status === 'complete') {
            const districts = result.districtList[0].districtList;
            districts.forEach(function(district) {
                const option = document.createElement('option');
                option.value = district.adcode;
                option.text = district.name;
                districtSelect.add(option);
            });
            console.log('✅ 区县加载完成，共', districts.length, '个');
        }
    });
}
