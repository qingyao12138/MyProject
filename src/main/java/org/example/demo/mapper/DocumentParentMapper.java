package org.example.demo.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.example.demo.entity.DocumentParent;
import org.example.demo.vo.ParentHit;

import java.util.Collection;
import java.util.List;

@Mapper
public interface DocumentParentMapper extends BaseMapper<DocumentParent> {

    /**
     * 按子块 ID 批量取父块正文，一次查询解决多个来源，避免 N+1。
     * <p>
     * 从子块出发 JOIN，而不是先查 parent_id 再查父表：子块的 parent_id 可能为空
     * （迁移未覆盖到的文档），INNER JOIN 会自然漏掉，调用方据此退回相邻块方案。
     */
    @Select("""
            <script>
            SELECT c.id       AS chunk_id,
                   p.id       AS parent_id,
                   p.content   AS content,
                   p.chapter   AS chapter
            FROM document_chunks c
            JOIN document_parents p ON p.id = c.parent_id
            WHERE c.id IN
            <foreach collection="chunkIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<ParentHit> findParentsByChunkIds(@Param("chunkIds") Collection<Long> chunkIds);

    /**
     * 把一批子块挂到同一个父块下。入库时用，避免逐块 update。
     */
    @Update("""
            <script>
            UPDATE document_chunks
            SET parent_id = #{parentId}
            WHERE id IN
            <foreach collection="chunkIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    int attachChunks(@Param("parentId") Long parentId, @Param("chunkIds") Collection<Long> chunkIds);
}
