package com.xync.mapper;

import com.xync.pojo.Waybill;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface AdminWaybillMapper {
    // 查看所有运单物流信息（支持状态筛选+模糊搜索+价格区间）
    @Select("<script>" +
            "SELECT w.*, u.username, d.drone_code FROM waybill w " +
            "LEFT JOIN user u ON w.user_id = u.id " +
            "LEFT JOIN drone d ON w.drone_id = d.id " +
            "WHERE 1=1 " +
            "<if test='status != null'>AND w.status = #{status}</if> " +
            "<if test='keyword != null and keyword != \"\"'>" +
            "AND (u.username LIKE CONCAT('%',#{keyword},'%') " +
            "OR w.start_address LIKE CONCAT('%',#{keyword},'%') " +
            "OR w.end_address LIKE CONCAT('%',#{keyword},'%') " +
            "OR d.drone_code LIKE CONCAT('%',#{keyword},'%')) " +
            "</if> " +
            "<if test='minPrice != null'>AND w.estimated_price &gt;= #{minPrice}</if> " +
            "<if test='maxPrice != null'>AND w.estimated_price &lt;= #{maxPrice}</if> " +
            "ORDER BY w.create_time DESC" +
            "</script>")
    List<Waybill> findAllWaybills(
            @Param("status") Integer status,
            @Param("keyword") String keyword,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice
    );

    /**
     * 根据运单 ID 查询详情（含用户名和无人机编号）
     * @param id 运单 ID
     * @return 运单对象
     */
    @Select("SELECT w.*, u.username, d.drone_code FROM waybill w " +
            "LEFT JOIN user u ON w.user_id = u.id " +
            "LEFT JOIN drone d ON w.drone_id = d.id " +
            "WHERE w.id = #{id}")
    Waybill findWaybillById(@Param("id") Integer id);

    // 审核运单并分配无人机
    @Update("UPDATE waybill SET status = #{status}, drone_id = #{droneId}, audit_time = #{auditTime} WHERE id = #{id}")
    int auditWaybill(@Param("id") Integer id, @Param("status") Integer status,
                     @Param("droneId") Integer droneId, @Param("auditTime") String auditTime);

    // 更新运单信息（管理员）
    @Update("UPDATE waybill SET goods_name = #{goodsName}, goods_weight = #{goodsWeight}, " +
            "start_address = #{startAddress}, end_address = #{endAddress}, estimated_price = #{estimatedPrice}, " +
            "status = #{status}, drone_id = #{droneId} WHERE id = #{id}")
    int updateWaybill(Waybill waybill);

}