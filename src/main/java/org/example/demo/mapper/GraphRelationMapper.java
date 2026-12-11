package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.GraphRelation;

import java.util.List;
import java.util.Map;

@Mapper
public interface GraphRelationMapper extends BaseMapper<GraphRelation> {

    /**
     * 取这些实体两端的所有边（一跳）。
     *
     * <p>问句命中的实体可能站在边的任一端：问「计算机学院」时它是部门，边指向导航；
     * 问「补办校园卡」时它是导航，边指向部门。两个方向都要查。
     * 连表把两端名字一起取回来，省得再按 id 回查一遍。
     */
    @Select("""
            <script>
            SELECT r.relation,
                   s.id AS source_id, s.name AS source_name, s.type AS source_type,
                   t.id AS target_id, t.name AS target_name, t.type AS target_type,
                   r.props AS props, r.weight AS weight
            FROM graph_relation r
            JOIN graph_entity s ON s.id = r.source_id
            JOIN graph_entity t ON t.id = r.target_id
            WHERE r.source_id IN
                <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
               OR r.target_id IN
                <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY r.weight DESC, r.id
            LIMIT #{limit}
            </script>
            """)
    List<Map<String, Object>> edgesOf(@Param("ids") List<Long> ids, @Param("limit") int limit);

    @Select("SELECT relation, count(*) AS total FROM graph_relation GROUP BY relation ORDER BY total DESC")
    List<Map<String, Object>> countByRelation();

    @Select("SELECT count(*) FROM graph_relation")
    long countAll();
}
