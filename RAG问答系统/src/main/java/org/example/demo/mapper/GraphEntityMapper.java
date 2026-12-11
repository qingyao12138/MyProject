package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.example.demo.entity.GraphEntity;

import java.util.List;
import java.util.Map;

@Mapper
public interface GraphEntityMapper extends BaseMapper<GraphEntity> {

    /**
     * 问句里出现了哪些实体。
     *
     * <p>匹配放在 SQL 里：节点只有百级，逐行 substring 足够快，也省得把整表拉进 JVM。
     * 按名长倒序，保证「计算机学院」先于「计算机」命中——短名往往是长名的一部分，
     * 先匹配长的才能落到正确实体。长度 < 2 的节点不参与（单字匹配噪声太大）。
     */
    @Select("""
            SELECT * FROM graph_entity
            WHERE char_length(norm_key) >= 2
              AND position(norm_key in #{normalized}) > 0
            ORDER BY char_length(norm_key) DESC
            LIMIT #{limit}
            """)
    List<GraphEntity> matchInQuestion(@Param("normalized") String normalized, @Param("limit") int limit);

    /** 按类型统计节点数，用于看板与重建结果 */
    @Select("SELECT type, count(*) AS total FROM graph_entity GROUP BY type ORDER BY type")
    List<Map<String, Object>> countByType();

    /** 重建前清空：关系表有 ON DELETE CASCADE，删实体即删边 */
    @Delete("DELETE FROM graph_entity")
    int clearAll();
}
