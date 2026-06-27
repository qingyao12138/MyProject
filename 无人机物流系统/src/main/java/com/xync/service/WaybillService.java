package com.xync.service;

import com.xync.pojo.Drone;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillTrace;

import java.math.BigDecimal;
import java.util.List;

public interface WaybillService {
    // 提交运单
    boolean submitWaybill(Waybill waybill, Integer userId);
    // 查询用户所有运单
    List<Waybill> getMyWaybills(Integer userId);
    // 查询运单详情
    Waybill getWaybillDetail(Integer id);
    // 取消运单
    boolean cancelWaybill(Integer id, Integer userId);
    // 获取运单的物流轨迹
    List<WaybillTrace> getWaybillTraces(Integer waybillId);
    // 删除已取消运单
    boolean deleteWaybill(Integer waybillId, Integer userId);
    // 新增条件查询方法（带用户 ID）
    List<Waybill> listByCondition(String waybillCode, String goodsName, Integer status, Integer userId);
    
    // 根据 ID 查询无人机信息
    Drone getDroneById(Integer id);
    // 查询所有无人机类型
    List<String> findAllDroneTypes();
    // 估算运单价格
   // BigDecimal calculateEstimatedPrice(BigDecimal goodsWeight, BigDecimal distance, String droneType);
    // 估算运单价格
    BigDecimal calculateEstimatedPrice(BigDecimal goodsWeight, BigDecimal distance);

}
