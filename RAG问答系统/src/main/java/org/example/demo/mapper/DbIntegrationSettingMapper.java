package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.example.demo.entity.DbIntegrationSetting;

@Mapper
public interface DbIntegrationSettingMapper extends BaseMapper<DbIntegrationSetting> {
}
