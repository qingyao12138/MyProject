package com.xync.service.impl;

import com.xync.constant.SystemConstants;
import com.xync.mapper.AdminWaybillMapper;
import com.xync.mapper.AdminUserMapper;
import com.xync.mapper.DroneMapper;
import com.xync.mapper.WeatherMapper;
import com.xync.mapper.WaybillTraceMapper;
import com.xync.pojo.Drone;
import com.xync.pojo.User;
import com.xync.pojo.Weather;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillTrace;
import com.xync.service.AmapWeatherService;
import com.xync.service.AdminService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理员服务实现类
 * 提供管理员后台管理功能，包括用户管理、运单审核、无人机管理、天气查询等
 */
@Service
public class AdminServiceImpl implements AdminService {

    private static final Logger logger = LoggerFactory.getLogger(AdminServiceImpl.class);

    @Autowired
    private AdminUserMapper adminUserMapper;
    @Autowired
    private AdminWaybillMapper adminWaybillMapper;
    @Autowired
    private DroneMapper droneMapper;
    @Autowired
    private WeatherMapper weatherMapper;
    @Autowired
    private WaybillTraceMapper waybillTraceMapper;
    @Autowired
    private AmapWeatherService amapWeatherService;

    /**
     * 添加管理员账户
     * @param user 管理员用户信息
     * @return true-添加成功，false-添加失败
     */
    @Override
    public boolean addAdmin(User user) {
        return adminUserMapper.addAdmin(user) > 0;
    }

    /**
     * 查询所有用户列表
     * @return 用户列表
     */
    @Override
    public List<User> findAllUsers() {
        return adminUserMapper.findAllUsers();
    }

    /**
     * 根据角色 ID 查询用户列表
     * @param roleId 角色 ID（1=普通用户，2=管理员）
     * @return 用户列表
     */
    @Override
    public List<User> findUsersByRole(Integer roleId) {
        return adminUserMapper.findUsersByRole(roleId);
    }

    /**
     * 搜索用户（支持关键词和角色筛选）
     * @param keyword 搜索关键词（用户名、手机号）
     * @param roleId 角色 ID（可选）
     * @return 匹配的用户列表
     */
    @Override
    public List<User> searchUsers(String keyword, Integer roleId) {
        return adminUserMapper.searchUsers(keyword, roleId);
    }

    /**
     * 更新用户信息（管理员操作）
     * @param user 包含更新信息的用户对象
     * @return true-更新成功，false-更新失败
     */
    @Override
    public boolean updateUser(User user) {
        return adminUserMapper.updateUser(user) > 0;
    }

    /**
     * 查询所有运单（支持状态、关键词、价格区间筛选）
     * @param status 运单状态（可选）
     * @param keyword 搜索关键词（运单号、货物名称）
     * @param minPrice 最低价格（可选）
     * @param maxPrice 最高价格（可选）
     * @return 运单列表
     */
    @Override
    public List<Waybill> findAllWaybills(Integer status, String keyword, BigDecimal minPrice, BigDecimal maxPrice) {
        return adminWaybillMapper.findAllWaybills(status, keyword, minPrice, maxPrice);
    }

    /**
     * 根据 ID 查询运单详情（优化：直接查询单条记录，避免全表扫描）
     * @param id 运单 ID
     * @return 运单对象
     */
    @Override
    public Waybill findWaybillById(Integer id) {
        return adminWaybillMapper.findWaybillById(id);
    }

    /**
     * 审核运单（核心业务逻辑）
     * 审核通过时自动分配可用无人机并将状态设为“运送中”
     * 审核拒绝时将状态设为“拒绝”
     * 
     * @param waybillId 运单 ID
     * @param auditResult 审核结果（1=通过，其他=拒绝）
     * @return true-审核成功，false-审核失败
     */
    @Override
    @Transactional
    public boolean auditWaybill(Integer waybillId, Integer auditResult) {
        // 1. 查询运单详情（优化：直接按 ID 查询，避免全表扫描）
        Waybill waybill = adminWaybillMapper.findWaybillById(waybillId);
        
        // 2. 校验：仅待审核 (status=0) 的运单可审核
        if (waybill == null || !SystemConstants.WAYBILL_STATUS_PENDING.equals(waybill.getStatus())) {
            return false;
        }

        // 3. 审核拒绝：状态设为 5(拒绝)
        if (!SystemConstants.AUDIT_RESULT_APPROVE.equals(auditResult)) {
            int rows = adminWaybillMapper.auditWaybill(waybillId, SystemConstants.WAYBILL_STATUS_REJECTED, null, LocalDateTime.now().toString());
            return rows > 0;
        }

        // 4. 审核通过：分配无人机 + 状态设为 1(运送中)
        // 4.1 优先根据用户选择的无人机类型分配
        Drone idleDrone = droneMapper.findIdleDroneByTypeAndWeight(
                waybill.getPreferredDroneType(),
                waybill.getGoodsWeight().doubleValue()
        );

        // 4.2 如果该类型没有可用无人机，尝试分配其他类型的空闲无人机
        if (idleDrone == null) {
            idleDrone = droneMapper.findIdleDroneByWeight(waybill.getGoodsWeight().doubleValue());
        }

        // 4.3 无可用无人机，审核失败
        if (idleDrone == null) {
            return false;
        }

        // 5. 更新运单状态为 1(运送中) + 分配无人机 ID
        int rows = adminWaybillMapper.auditWaybill(
                waybillId,
                SystemConstants.WAYBILL_STATUS_DELIVERING,
                idleDrone.getId(),
                LocalDateTime.now().toString()
        );

        // 6. 更新无人机状态为忙碌 (status=1)
        if (rows > 0) {
            droneMapper.updateDroneStatus(
                    idleDrone.getId(),
                    SystemConstants.DRONE_STATUS_BUSY,
                    LocalDateTime.now().toString()
            );
        }

        return rows > 0;
    }

    /**
     * 更新运单信息（管理员操作）
     * @param waybill 包含更新信息的运单对象
     * @return true-更新成功，false-更新失败
     */
    @Override
    public boolean updateWaybill(Waybill waybill) {
        return adminWaybillMapper.updateWaybill(waybill) > 0;
    }

    /**
     * 查询运单轨迹列表
     * @param waybillId 运单 ID
     * @return 轨迹记录列表
     */
    @Override
    public List<WaybillTrace> getWaybillTraces(Integer waybillId) {
        return waybillTraceMapper.findByWaybillId(waybillId);
    }

    /**
     * 查询所有无人机列表
     * @return 无人机列表
     */
    @Override
    public List<Drone> findAllDrones() {
        return droneMapper.findAllDrones();
    }

    /**
     * 根据 ID 查询无人机详情
     * @param id 无人机 ID
     * @return 无人机对象
     */
    @Override
    public Drone findDroneById(Integer id) {
        return droneMapper.findDroneById(id);
    }

    /**
     * 添加新无人机
     * @param drone 无人机信息
     * @return true-添加成功，false-添加失败
     */
    @Override
    public boolean addDrone(Drone drone) {
        return droneMapper.addDrone(drone) > 0;
    }

    /**
     * 删除无人机
     * @param id 无人机 ID
     * @return true-删除成功，false-删除失败
     */
    @Override
    public boolean deleteDrone(Integer id) {
        return droneMapper.deleteDrone(id) > 0;
    }

    /**
     * 更新无人机信息
     * @param drone 包含更新信息的无人机对象
     * @return true-更新成功，false-更新失败
     */
    @Override
    public boolean updateDrone(Drone drone) {
        drone.setUpdateTime(LocalDateTime.now());
        return droneMapper.updateDrone(drone) > 0;
    }

    /**
     * 查询所有地区的天气信息（从高德 API 获取实时数据）
     * @return 天气信息列表
     */
    @Override
    public List<Weather> findAllWeathers() {
        // 从高德 API 获取实时天气数据
        return amapWeatherService.getAllWeathers();
    }

    /**
     * 查询所有无人机类型名称
     * @return 无人机类型列表
     */
    @Override
    public List<String> findAllDroneTypes() {
        return droneMapper.findAllDroneTypes();
    }

    /**
     * 根据类型名称查询无人机列表
     * @param droneType 无人机类型名称
     * @return 无人机列表
     */
    @Override
    public List<Drone> findDronesByType(String droneType) {
        return droneMapper.findDronesByType(droneType);
    }

    /**
     * 搜索无人机（支持关键词和状态筛选）
     * @param keyword 搜索关键词（无人机编号）
     * @param status 无人机状态（可选）
     * @return 匹配的无人机列表
     */
    @Override
    public List<Drone> searchDrones(String keyword, Integer status) {
        return droneMapper.searchDrones(keyword, status);
    }
    
    /**
     * 获取无人机位置信息（统一接口，避免代码重复）
     * @param droneId 无人机 ID
     * @return 包含位置信息的 Map
     */
    @Override
    public java.util.Map<String, Object> getDroneLocationInfo(Integer droneId) {
        java.util.Map<String, Object> result = new java.util.HashMap<>();
        
        try {
            Drone drone = findDroneById(droneId);
            
            if (drone != null) {
                java.util.Map<String, Object> location = new java.util.HashMap<>();
                location.put("longitude", drone.getCurrentLongitude());
                location.put("latitude", drone.getCurrentLatitude());
                location.put("address", drone.getCurrentAddress());
                location.put("updateTime", drone.getUpdateTime());
                location.put("status", drone.getStatus() == 0 ? "空闲" : 
                                          drone.getStatus() == 1 ? "忙碌" : 
                                          drone.getStatus() == 2 ? "故障" : "维护中");
                
                result.put("success", true);
                result.put("location", location);
            } else {
                result.put("success", false);
                result.put("message", "无人机不存在");
            }
        } catch (Exception e) {
            logger.error("获取无人机位置失败", e);
            result.put("success", false);
            result.put("message", "获取位置失败：" + e.getMessage());
        }
        
        return result;
    }
}
