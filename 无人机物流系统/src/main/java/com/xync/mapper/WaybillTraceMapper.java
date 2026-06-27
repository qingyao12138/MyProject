package com.xync.mapper;

import com.xync.pojo.WaybillTrace;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface WaybillTraceMapper {
    // 根据运单ID查询所有轨迹记录
    @Select("SELECT * FROM waybill_trace WHERE waybill_id = #{waybillId} ORDER BY create_time ASC")
    List<WaybillTrace> findByWaybillId(@Param("waybillId") Integer waybillId);
    // 根据运单ID删除所有轨迹
    @Delete("DELETE FROM waybill_trace WHERE waybill_id = #{waybillId}")
    int deleteByWaybillId(@Param("waybillId") Integer waybillId);
}