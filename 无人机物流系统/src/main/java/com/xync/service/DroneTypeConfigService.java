package com.xync.service;

import com.xync.pojo.DroneTypeConfig;
import java.util.List;

public interface DroneTypeConfigService {
    // 查询所有类型配置
    List<DroneTypeConfig> findAllConfigs();

    // 根据类型名称查询配置
    DroneTypeConfig findByTypeName(String typeName);

    // 根据 ID 查询配置
    DroneTypeConfig findById(Integer id);
}
