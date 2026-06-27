package com.xync.service.impl;

import com.xync.mapper.DroneTypeConfigMapper;
import com.xync.pojo.DroneTypeConfig;
import com.xync.service.DroneTypeConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DroneTypeConfigServiceImpl implements DroneTypeConfigService {

    @Autowired
    private DroneTypeConfigMapper droneTypeConfigMapper;

    @Override
    public List<DroneTypeConfig> findAllConfigs() {
        return droneTypeConfigMapper.findAllConfigs();
    }

    @Override
    public DroneTypeConfig findByTypeName(String typeName) {
        return droneTypeConfigMapper.findByTypeName(typeName);
    }

    @Override
    public DroneTypeConfig findById(Integer id) {
        return droneTypeConfigMapper.findById(id);
    }
}
