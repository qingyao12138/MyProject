package com.xync.service;

import com.xync.pojo.Drone;
import com.xync.pojo.User;
import com.xync.pojo.Weather;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillTrace;

import java.math.BigDecimal;
import java.util.List;

public interface AdminService {
    // 添加管理员
    boolean addAdmin(User user);
    // 查看所有用户
    List<User> findAllUsers();
    // 按角色查询用户
    List<User> findUsersByRole(Integer roleId);
    // 模糊搜索用户
    List<User> searchUsers(String keyword, Integer roleId);
    // 更新用户信息
    boolean updateUser(User user);
    // 查看所有运单（支持状态筛选 + 模糊搜索 + 价格区间）
    List<Waybill> findAllWaybills(Integer status, String keyword, BigDecimal minPrice, BigDecimal maxPrice);
    // 根据 ID 查询运单详情
    Waybill findWaybillById(Integer id);
    // 审核运单并分配无人机（修改：审核通过直接设为运送中 (2)，不再用已调度 (1)）
    boolean auditWaybill(Integer waybillId, Integer auditResult);
    // 更新运单信息（管理员）
    boolean updateWaybill(Waybill waybill);
    // 查看运单轨迹
    List<WaybillTrace> getWaybillTraces(Integer waybillId);
    // 查看所有无人机
    List<Drone> findAllDrones();
    // 根据 ID 查询无人机详情
    Drone findDroneById(Integer id);
    // 添加无人机
    boolean addDrone(Drone drone);
    // 删除无人机
    boolean deleteDrone(Integer id);
    // 更新无人机信息
    boolean updateDrone(Drone drone);
    // 查看所有天气
    List<Weather> findAllWeathers();
    // 查询所有无人机类型
    List<String> findAllDroneTypes();
    // 根据类型查询无人机
    List<Drone> findDronesByType(String droneType);
    // 搜索无人机（支持编号、状态筛选）
    List<Drone> searchDrones(String keyword, Integer status);
    
    /**
     * 获取无人机位置信息（统一接口，供所有 Controller 调用）
     * @param droneId 无人机 ID
     * @return 包含位置信息的 Map
     */
    java.util.Map<String, Object> getDroneLocationInfo(Integer droneId);
}
