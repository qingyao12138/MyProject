/**\n * 评论服务接口\n * 定义了评论相关的业务操作方法，包括评论的增删改查、审核、嵌套结构构建等功能\n */
package org.example.service;

import org.example.entity.Comment;

import java.util.List;
import java.util.Map;

public interface CommentService {

    /**\n     * 保存评论\n     * \n     * @param comment 要保存的评论对象\n     */
    void save(Comment comment);

    /**\n     * 根据文章ID获取评论列表\n     * \n     * @param articleId 文章的唯一标识ID\n     * @return 指定文章的所有评论列表\n     */
    List<Comment> listByArticleId(Long articleId);

    // 获取评论的子评论
    /**\n     * 根据父评论ID获取子评论列表\n     * \n     * @param parentId 父评论的唯一标识ID\n     * @return 指定父评论的所有子评论列表\n     */
    List<Comment> listByParentId(Long parentId);

    /**\n     * 获取所有评论\n     * \n     * @return 所有评论的列表\n     */
    List<Comment> listAll();

    /**\n     * 根据ID删除评论\n     * \n     * @param id 要删除的评论ID\n     */
    void deleteById(Long id);

    /**\n     * 根据ID获取评论\n     * \n     * @param id 评论的唯一标识ID\n     * @return 对应ID的评论对象，如果不存在则返回null\n     */
    Comment getById(Long id);

    // 更新评论状态
    /**\n     * 更新评论状态\n     * \n     * @param id 评论的唯一标识ID\n     * @param status 新的评论状态\n     */
    void updateStatus(Long id, String status);

    // 获取所有待审核评论
    /**\n     * 获取所有待审核评论\n     * \n     * @return 所有待审核评论的列表\n     */
    List<Comment> listPendingComments();
    
    // 按文章分组获取评论
    /**\n     * 按文章分组获取评论\n     * \n     * @return 以文章ID为键，评论列表为值的映射\n     */
    Map<Long, List<Comment>> groupCommentsByArticle();
    
    // 按文章分组获取待审核评论
    /**\n     * 按文章分组获取待审核评论\n     * \n     * @return 以文章ID为键，待审核评论列表为值的映射\n     */
    Map<Long, List<Comment>> groupPendingCommentsByArticle();

    
    // 获取评论总数
    /**\n     * 获取文章的评论总数\n     * \n     * @param articleId 文章的唯一标识ID\n     * @return 指定文章的评论总数\n     */
    int countByArticleId(Long articleId);
    
    // 获取评论的回复情况
    /**\n     * 获取评论的回复情况\n     * \n     * @param comments 评论列表\n     * @return 以评论ID为键，是否有回复为值的映射\n     */
    Map<Long, Boolean> getCommentHasRepliesMap(List<Comment> comments);
    
    // 获取评论的回复计数
    /**\n     * 获取评论的回复计数\n     * \n     * @param comments 评论列表\n     * @return 以评论ID为键，回复数量为值的映射\n     */
    Map<Long, Integer> getCommentReplyCountsMap(List<Comment> comments);
    
    // 构建嵌套评论结构
    /**\n     * 构建嵌套评论结构\n     * \n     * @param comments 评论列表\n     * @return 嵌套结构的评论列表\n     */
    List<Comment> buildNestedComments(List<Comment> comments);
}