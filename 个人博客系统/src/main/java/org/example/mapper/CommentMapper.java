package org.example.mapper;

import org.example.entity.Comment;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface CommentMapper {

    /**\n     * 根据文章ID查询评论列表\n     * 只返回已通过审核的评论（状态为APPROVED或NULL），按创建时间倒序排列\n     * \n     * @param articleId 文章的唯一标识ID\n     * @return 指定文章的已审核评论列表\n     */
    @Select("SELECT id, article_id, nickname, content, create_time, parent_id, level, status FROM comment WHERE article_id = #{articleId} AND (status = 'APPROVED' OR status IS NULL) ORDER BY create_time DESC")
    List<Comment> listByArticleId(@Param("articleId") Long articleId);

    /**\n     * 根据父评论ID查询子评论列表\n     * 只返回已通过审核的评论（状态为APPROVED或NULL），按创建时间倒序排列\n     * \n     * @param parentId 父评论的唯一标识ID\n     * @return 指定父评论的已审核子评论列表\n     */
    @Select("SELECT id, article_id, nickname, content, create_time, parent_id, level, status FROM comment WHERE parent_id = #{parentId} AND (status = 'APPROVED' OR status IS NULL) ORDER BY create_time DESC")
    List<Comment> listByParentId(@Param("parentId") Long parentId);

    /**\n     * 查询所有评论\n     * 按创建时间倒序排列\n     * \n     * @return 所有评论的列表\n     */
    @Select("SELECT id, article_id, nickname, content, create_time, parent_id, level, status FROM comment ORDER BY create_time DESC")
    List<Comment> findAll();

    /**\n     * 根据ID查询评论\n     * \n     * @param id 评论的唯一标识ID\n     * @return 对应ID的评论对象，如果不存在则返回null\n     */
    @Select("SELECT id, article_id, nickname, content, create_time, parent_id, level, status FROM comment WHERE id = #{id}")
    Comment findById(@Param("id") Long id);

    // 查询待审核的评论
    /**\n     * 查询所有待审核的评论\n     * 按创建时间倒序排列\n     * \n     * @return 所有待审核评论的列表\n     */
    @Select("SELECT id, article_id, nickname, content, create_time, parent_id, level, status FROM comment WHERE status = 'PENDING' ORDER BY create_time DESC")
    List<Comment> findPendingComments();

    /**\n     * 插入新评论\n     * 将评论对象插入到评论表中，并自动生成主键ID\n     * \n     * @param comment 要插入的评论对象\n     */
    @Insert("INSERT INTO comment(article_id, nickname, content, create_time, parent_id, level, status) VALUES(#{articleId}, #{nickname}, #{content}, now(), #{parentId}, #{level}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Comment comment);

    /**\n     * 根据ID删除评论\n     * \n     * @param id 要删除的评论ID\n     */
    @Delete("DELETE FROM comment WHERE id = #{id}")
    void deleteById(@Param("id") Long id);

    /**\n     * 根据文章ID删除评论\n     * 删除指定文章的所有评论\n     * \n     * @param articleId 文章的唯一标识ID\n     */
    @Delete("DELETE FROM comment WHERE article_id = #{articleId}")
    void deleteByArticleId(@Param("articleId") Long articleId);

    // 更新评论状态
    /**\n     * 更新评论状态\n     * \n     * @param id 评论的唯一标识ID\n     * @param status 新的评论状态\n     */
    @Update("UPDATE comment SET status = #{status} WHERE id = #{id}")
    void updateStatus(@Param("id") Long id, @Param("status") String status);
}