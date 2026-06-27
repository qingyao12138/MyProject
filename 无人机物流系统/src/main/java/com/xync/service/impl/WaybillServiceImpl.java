package com.xync.service.impl;

import com.xync.constant.SystemConstants;
import com.xync.mapper.AdminWaybillMapper;
import com.xync.mapper.DroneMapper;
import com.xync.mapper.WaybillMapper;
import com.xync.mapper.WaybillTraceMapper;
import com.xync.pojo.Drone;
import com.xync.pojo.DroneTypeConfig;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillTrace;
import com.xync.service.DroneTypeConfigService;
import com.xync.service.WaybillService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class WaybillServiceImpl implements WaybillService {

    private static final Logger logger = LoggerFactory.getLogger(WaybillServiceImpl.class);

    @Autowired
    private WaybillMapper waybillMapper;
    @Autowired
    private DroneMapper droneMapper;
    @Autowired
    private WaybillTraceMapper waybillTraceMapper;
    @Autowired
    private AdminWaybillMapper adminWaybillMapper;
    @Autowired
    private DroneTypeConfigService droneTypeConfigService;

    /**
     * 提交新运单
     * @param waybill 运单信息
     * @param userId 用户 ID
     * @return true-提交成功，false-提交失败
     */
    @Override
    public boolean submitWaybill(Waybill waybill, Integer userId) {
        // 1. 生成唯一运单号：WB + 时间戳 + 4位随机数
        String code = "WB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0,4);
        waybill.setWaybillCode(code);
        waybill.setUserId(userId);
        waybill.setStatus(SystemConstants.WAYBILL_STATUS_PENDING); // 初始状态：待审核
        return waybillMapper.addWaybill(waybill) > 0;
    }

    /**
     * 查询用户的运单列表
     * @param userId 用户 ID
     * @return 运单列表
     */
    @Override
    public List<Waybill> getMyWaybills(Integer userId) {
        return waybillMapper.findByUserId(userId);
    }

    /**
     * 查询运单详情
     * @param id 运单 ID
     * @return 运单对象
     */
    @Override
    public Waybill getWaybillDetail(Integer id) {
        return waybillMapper.findById(id);
    }

    /**
     * 取消运单（仅允许取消待审核和已调度的运单）
     * @param id 运单 ID
     * @param userId 用户 ID（用于权限校验）
     * @return true-取消成功，false-取消失败
     */
    @Override
    public boolean cancelWaybill(Integer id, Integer userId) {
        // 1. 查询运单
        Waybill waybill = waybillMapper.findById(id);
        if (waybill == null) {
            return false;
        }
        
        // 2. 校验权限：必须是运单所有者
        if (waybill.getUserId() == null || !waybill.getUserId().equals(userId)) {
            return false;
        }
        
        // 3. 校验状态：仅允许取消待审核(0)和已调度(1)的运单
        if (!SystemConstants.WAYBILL_STATUS_PENDING.equals(waybill.getStatus()) && 
            !SystemConstants.WAYBILL_STATUS_DELIVERING.equals(waybill.getStatus())) {
            return false;
        }
        
        // 4. 执行取消操作（状态设为 4）
        int rows = waybillMapper.cancelWaybill(id);
        return rows > 0;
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
     * 删除运单（仅允许删除已取消的运单）
     * @param waybillId 运单 ID
     * @param userId 用户 ID（用于权限校验）
     * @return true-删除成功，false-删除失败
     */
    @Override
    public boolean deleteWaybill(Integer waybillId, Integer userId) {
        // 1. 查询运单
        Waybill waybill = waybillMapper.findById(waybillId);
        
        // 2. 校验：必须是自己的运单，且状态为已取消(4)
        if (waybill == null || !waybill.getUserId().equals(userId) || 
            !SystemConstants.WAYBILL_STATUS_CANCELLED.equals(waybill.getStatus())) {
            return false;
        }
        
        // 3. 先删除关联的物流轨迹（如果有外键约束）
        waybillTraceMapper.deleteByWaybillId(waybillId);
        
        // 4. 删除运单
        return waybillMapper.deleteById(waybillId) > 0;
    }
    
    /**
     * 条件查询运单列表（支持运单号、货物名称、状态筛选）
     * @param waybillCode 运单号（可选）
     * @param goodsName 货物名称（可选）
     * @param status 运单状态（可选）
     * @param userId 用户 ID（可选）
     * @return 匹配的运单列表
     */
    @Override
    public List<Waybill> listByCondition(String waybillCode, String goodsName, Integer status, Integer userId) {
        // 直接调用 Mapper 的动态 SQL 方法
        return waybillMapper.selectByCondition(waybillCode, goodsName, status, userId);
    }
    
    /**
     * 根据 ID 查询无人机信息
     * @param id 无人机 ID
     * @return 无人机对象
     */
    @Override
    public Drone getDroneById(Integer id) {
        return droneMapper.findDroneById(id);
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
     * 计算运单预估价格（基于无人机类型配置）
     * @param goodsWeight 货物重量（kg）
     * @param distance 配送距离（km）
     * @return 预估价格（元）
     */
    @Override
    public BigDecimal calculateEstimatedPrice(BigDecimal goodsWeight, BigDecimal distance) {
        // 1. 获取所有无人机类型配置
        List<DroneTypeConfig> allConfigs = droneTypeConfigService.findAllConfigs();

        if (allConfigs == null || allConfigs.isEmpty()) {
            // 如果没有配置，使用默认计费规则
            return calculateDefaultPrice(goodsWeight, distance, null);
        }

        DroneTypeConfig selectedConfig = null;

        // 2. 根据货物重量自动匹配最合适的类型 (排除超远程应急)
        // 匹配规则：找到能承载该重量且最接近的配置
        for (DroneTypeConfig config : allConfigs) {
            // 排除超远程应急类型
            if ("超远程应急".equals(config.getTypeName())) {
                continue;
            }

            if (goodsWeight.compareTo(config.getMinLoad()) >= 0 &&
                    goodsWeight.compareTo(config.getMaxLoad()) <= 0) {
                selectedConfig = config;
                break;
            }
        }

        // 3. 如果重量超出所有类型范围，选择最大载重的类型 (排除应急)
        if (selectedConfig == null) {
            DroneTypeConfig maxLoadConfig = null;
            for (DroneTypeConfig config : allConfigs) {
                // 排除超远程应急
                if ("超远程应急".equals(config.getTypeName())) {
                    continue;
                }
                if (maxLoadConfig == null || config.getMaxLoad().compareTo(maxLoadConfig.getMaxLoad()) > 0) {
                    maxLoadConfig = config;
                }
            }
            selectedConfig = maxLoadConfig;
        }

        // 4. 使用选中的配置计算价格
        return calculateDefaultPrice(goodsWeight, distance, selectedConfig);
    }

    /**
     * 根据配置计算价格（内部方法）
     * @param goodsWeight 货物重量 (kg)
     * @param distance 距离 (km)
     * @param config 无人机类型配置（为 null 时使用默认值）
     * @return 估算价格
     */
    private BigDecimal calculateDefaultPrice(BigDecimal goodsWeight, BigDecimal distance, DroneTypeConfig config) {
        // 1. 默认计费参数
        BigDecimal baseFee = new BigDecimal("10.00"); // 起步价
        BigDecimal distanceUnitPrice = new BigDecimal("2.00"); // 每公里单价
        BigDecimal weightUnitPrice = new BigDecimal("5.00"); // 每公斤单价
        BigDecimal emergencyRate = new BigDecimal("1.5"); // 应急加价系数

        // 2. 如果提供了配置，使用配置的参数
        if (config != null) {
            baseFee = config.getBaseFee() != null ? config.getBaseFee() : baseFee;
            distanceUnitPrice = config.getDistanceUnitPrice() != null ? config.getDistanceUnitPrice() : distanceUnitPrice;
            weightUnitPrice = config.getWeightUnitPrice() != null ? config.getWeightUnitPrice() : weightUnitPrice;
            emergencyRate = config.getEmergencyRate() != null ? config.getEmergencyRate() : emergencyRate;
        }

        // 3. 基础价格计算：起步费 + 里程费 + 重量费
        BigDecimal mileageFee = distance.multiply(distanceUnitPrice);
        BigDecimal weightFee = goodsWeight.multiply(weightUnitPrice);
        BigDecimal basePrice = baseFee.add(mileageFee).add(weightFee);

        // 4. 应急加价 50%（如果是应急类型）
        if (config != null && config.getTypeName() != null &&
                config.getTypeName().contains("应急")) {
            basePrice = basePrice.multiply(emergencyRate);
        }

        // 5. 保留 2 位小数，四舍五入
        return basePrice.setScale(2, RoundingMode.HALF_UP);
    }

}
