package com.xync.service;

import com.xync.pojo.Drone;
import com.xync.pojo.DroneOperation;
import java.util.List;

public interface DroneOperationService {

    /**
     * 记录无人机操作
     */
    DroneOperation recordOperation(Integer droneId, Integer userId, String operationType, 
                                   String operationName, String voiceCommand, String aiResponse);
    
    /**
     * 更新无人机操作（包含图片 URL）
     */
    void updateOperation(DroneOperation operation);
    
    void updateOperationStatus(Integer operationId, String status, String result);

    /**
     * 查询用户的操作历史
     */
    List<DroneOperation> getUserOperations(Integer userId);

    /**
     * 查询无人机的操作历史
     */
    List<DroneOperation> getDroneOperations(Integer droneId);
    
    /**
     * 根据编号获取无人机
     */
    Drone getDroneByCode(String droneCode);
    
    /**
     * 根据 ID 获取无人机
     */
    Drone getDroneById(Integer droneId);
    
    /**
     * 更新无人机信息
     */
    void updateDrone(Drone drone);
}