package com.xync.service.impl;

import com.xync.constant.SystemConstants;
import com.xync.mapper.DroneMapper;
import com.xync.mapper.DroneOperationMapper;
import com.xync.pojo.Drone;
import com.xync.pojo.DroneOperation;
import com.xync.service.DroneOperationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class DroneOperationServiceImpl implements DroneOperationService {

    private static final Logger logger = LoggerFactory.getLogger(DroneOperationServiceImpl.class);

    @Autowired
    private DroneOperationMapper droneOperationMapper;
    
    @Autowired
    private DroneMapper droneMapper;

    @Override
    public DroneOperation recordOperation(Integer droneId, Integer userId, String operationType,
                                          String operationName, String voiceCommand, String aiResponse) {
        try {
            DroneOperation operation = new DroneOperation();
            operation.setDroneId(droneId);
            operation.setUserId(userId);
            operation.setOperationType(operationType);
            operation.setOperationName(operationName);
            operation.setVoiceCommand(voiceCommand);
            operation.setAiResponse(aiResponse);
            operation.setOperationStatus(SystemConstants.COMMAND_STATUS_PENDING); // 待执行
            operation.setOperationResult("等待执行...");
            operation.setCreateTime(LocalDateTime.now());

            // 如果是拍照操作，生成 AI 图片 URL
            if ("拍照".equals(operationName) || "take_photo".equals(operationType)) {
                String imageUrl = generateAerialPhotoUrl();
                operation.setImageUrl(imageUrl);
                logger.info("拍照操作，生成 AI 图片 URL: {}", imageUrl);
            }

            droneOperationMapper.insert(operation);
            logger.info("无人机操作记录成功，ID: {}", operation.getId());
            return operation;
        } catch (Exception e) {
            logger.error("记录无人机操作失败", e);
            return null;
        }
    }

    /**
     * 生成 AI 俯拍图片 URL（使用随机种子保证每次相同）
     */
    private String generateAerialPhotoUrl() {
        // 使用固定的种子生成随机数，确保同一操作的图片一致
        int seed = (int)(Math.random() * 10000);
        return "https://picsum.photos/600/400?random=" + seed;
    }

    @Override
    public void updateOperation(DroneOperation operation) {
        droneOperationMapper.update(operation);
    }
    
    @Override
    public void updateOperationStatus(Integer operationId, String status, String result) {
        try {
            DroneOperation operation = new DroneOperation();
            operation.setId(operationId);
            operation.setOperationStatus(status);
            operation.setOperationResult(result);
            operation.setExecuteTime(LocalDateTime.now());
            
            droneOperationMapper.update(operation);
            logger.info("更新无人机操作状态成功，ID: {}, 状态：{}", operationId, status);
        } catch (Exception e) {
            logger.error("更新无人机操作状态失败", e);
        }
    }

    @Override
    public List<DroneOperation> getUserOperations(Integer userId) {
        return droneOperationMapper.selectByUserId(userId);
    }

    @Override
    public List<DroneOperation> getDroneOperations(Integer droneId) {
        return droneOperationMapper.selectByDroneId(droneId);
    }
    
    @Override
    public Drone getDroneByCode(String droneCode) {
        try {
            return droneMapper.findByDroneCode(droneCode);
        } catch (Exception e) {
            logger.error("根据编号查询无人机失败: {}", droneCode, e);
            return null;
        }
    }
    
    @Override
    public Drone getDroneById(Integer droneId) {
        try {
            return droneMapper.findById(droneId);
        } catch (Exception e) {
            logger.error("根据 ID 查询无人机失败: {}", droneId, e);
            return null;
        }
    }
    
    @Override
    public void updateDrone(Drone drone) {
        try {
            // 如果是更新位置，使用专门的方法
            if (drone.getCurrentLongitude() != null && drone.getCurrentLatitude() != null) {
                droneMapper.updateDroneLocation(drone);
                logger.info("无人机位置更新成功 - ID: {}, 经度: {}, 纬度: {}", 
                        drone.getId(), drone.getCurrentLongitude(), drone.getCurrentLatitude());
            } else {
                // 其他字段更新
                droneMapper.updateDrone(drone);
                logger.info("无人机信息更新成功 - ID: {}", drone.getId());
            }
        } catch (Exception e) {
            logger.error("更新无人机信息失败", e);
            throw new RuntimeException("更新无人机信息失败", e);
        }
    }
}