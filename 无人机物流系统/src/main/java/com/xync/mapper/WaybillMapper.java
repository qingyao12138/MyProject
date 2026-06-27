package com.xync.mapper;

import com.xync.pojo.Waybill;
import org.apache.ibatis.annotations.*;
import java.util.List;

/**
 * 运单数据访问接口（Waybill 表）
 * 
 * 提供运单的增删改查、条件搜索等业务操作
 */
@Mapper
public interface WaybillMapper {

    /**
     * 添加新运单（初始状态 status=0 待审核）
     * @param waybill 运单对象
     * @return 影响的行数
     */
    @Insert("INSERT INTO waybill(waybill_code, user_id, goods_name, goods_weight, " +
            "start_address, end_address, status, estimated_price, is_urgent) " +
            "VALUES(#{waybillCode}, #{userId}, #{goodsName}, #{goodsWeight}, " +
            "#{startAddress}, #{endAddress}, 0, #{estimatedPrice}, #{isUrgent})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int addWaybill(Waybill waybill);

    /**
     * 根据用户 ID 查询该用户所有运单
     * @param userId 用户 ID
     * @return 运单列表（按创建时间降序）
     */
    @Select("SELECT id, waybill_code, goods_name, status, user_id FROM waybill WHERE user_id = #{userId} ORDER BY create_time DESC")
    List<Waybill> findByUserId(@Param("userId") Integer userId);

    /**
     * 根据运单 ID 查询运单详情
     * @param id 运单 ID
     * @return 运单对象
     */
    @Select("SELECT * FROM waybill WHERE id = #{id}")
    Waybill findById(@Param("id") Integer id);

    /**
     * 取消运单（仅待审核状态可取消，status 设为 4）
     * @param id 运单 ID
     * @return 影响的行数
     */
    @Update("UPDATE waybill SET status = 4 WHERE id = #{id} AND status IN (0)")
    int cancelWaybill(@Param("id") Integer id);
    
    /**
     * 根据 ID 删除运单
     * @param id 运单 ID
     * @return 影响的行数
     */
    @Delete("DELETE FROM waybill WHERE id = #{id}")
    int deleteById(@Param("id") Integer id);
    
    /**
     * 动态条件查询运单列表（支持运单号、货物名称、状态、用户 ID 筛选）
     * @param waybillCode 运单号（可选，模糊匹配）
     * @param goodsName 货物名称（可选，模糊匹配）
     * @param status 运单状态（可选）
     * @param userId 用户 ID（可选）
     * @return 匹配的运单列表（按创建时间降序）
     */
    @Select("<script>"
            + "SELECT * FROM waybill "
            + "<where>"
            + "  <if test='userId != null'>"
            + "    user_id = #{userId}"
            + "  </if>"
            + "  <if test=\"waybillCode != null and waybillCode != ''\">"
            + "    AND waybill_code LIKE CONCAT('%', #{waybillCode}, '%')"
            + "  </if>"
            + "  <if test=\"goodsName != null and goodsName != ''\">"
            + "    AND goods_name LIKE CONCAT('%', #{goodsName}, '%')"
            + "  </if>"
            + "  <if test='status != null'>"
            + "    AND status = #{status}"
            + "  </if>"
            + "</where>"
            + " ORDER BY create_time DESC"
            + "</script>")
    List<Waybill> selectByCondition(
            @Param("waybillCode") String waybillCode,
            @Param("goodsName") String goodsName,
            @Param("status") Integer status,
            @Param("userId") Integer userId
    );
}