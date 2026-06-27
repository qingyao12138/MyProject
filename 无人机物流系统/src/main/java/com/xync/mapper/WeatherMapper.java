package com.xync.mapper;

import com.xync.pojo.Weather;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface WeatherMapper {
    // 查看所有天气信息（从数据库）
    @Select("SELECT * FROM weather ORDER BY update_time DESC")
    List<Weather> findAllWeathers();
    
    // 从高德 API 获取所有城市天气信息（新增）
    default List<Weather> getAllWeathersFromAmap() {
        // 此方法由 Service 层实现，Mapper 层保留接口以兼容旧代码
        return null;
    }
}