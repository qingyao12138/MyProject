/**\n * 文章数据访问接口\n * 定义了与文章表相关的数据库操作方法，包括文章的增删改查、搜索、统计等功能\n * 使用MyBatis注解方式实现SQL映射\n */
package org.example.mapper;

import org.example.entity.Article;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ArticleMapper {

    /**\n     * 根据ID查询文章信息\n     * 通过LEFT JOIN连接用户表获取作者名称\n     * \n     * @param id 文章的唯一标识ID\n     * @return 对应ID的文章对象，如果不存在则返回null\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.id = #{id}")
    Article findById(@Param("id") Long id);

    /**\n     * 查询所有已发布的文章\n     * 通过LEFT JOIN连接用户表获取作者名称，按创建时间倒序排列\n     * \n     * @return 所有已发布的文章列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.status = 'PUBLISHED' ORDER BY a.create_time DESC")
    List<Article> findAll();
    
    /**\n     * 查询所有文章（包括隐藏的文章），仅用于管理员访问\n     * 通过LEFT JOIN连接用户表获取作者名称，按创建时间倒序排列\n     * \n     * @return 所有文章列表，包括已发布和已隐藏的文章\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.status = 'PUBLISHED' ORDER BY a.create_time DESC")
    List<Article> findAllForAdmin();
    
    /**\n     * 查询最近发布的文章\n     * 通过LEFT JOIN连接用户表获取作者名称，限制返回数量，按创建时间倒序排列\n     * \n     * @param limit 要返回的文章数量限制\n     * @return 最近发布的文章列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.status = 'PUBLISHED' AND (a.is_hidden IS NULL OR a.is_hidden = 0) ORDER BY a.create_time DESC LIMIT #{limit}")
    List<Article> findRecent(@Param("limit") int limit);
    
    /**\n     * 根据作者ID查询文章\n     * 通过LEFT JOIN连接用户表获取作者名称，按创建时间倒序排列\n     * \n     * @param authorId 作者的唯一标识ID\n     * @return 指定作者的所有文章列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.author_id = #{authorId} ORDER BY a.create_time DESC")
    List<Article> findByAuthorId(@Param("authorId") Long authorId);
    
    /**\n     * 根据作者ID查询已发布且未隐藏的文章\n     * 通过LEFT JOIN连接用户表获取作者名称，按创建时间倒序排列\n     * \n     * @param authorId 作者的唯一标识ID\n     * @return 指定作者的已发布且未隐藏的文章列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.author_id = #{authorId} AND a.status = 'PUBLISHED' AND (a.is_hidden IS NULL OR a.is_hidden = 0) ORDER BY a.create_time DESC")
    List<Article> findPublishedByAuthorId(@Param("authorId") Long authorId);
    
    /**\n     * 根据分类ID查询文章\n     * 通过LEFT JOIN连接用户表获取作者名称，只返回已发布且未隐藏的文章，按创建时间倒序排列\n     * \n     * @param categoryId 分类的唯一标识ID\n     * @return 属于指定分类的已发布且未隐藏的文章列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.category_id = #{categoryId} AND a.status = 'PUBLISHED' AND (a.is_hidden IS NULL OR a.is_hidden = 0) ORDER BY a.create_time DESC")
    List<Article> findByCategoryId(@Param("categoryId") Long categoryId);

    /**\n     * 插入新文章\n     * 将文章对象插入到文章表中，并自动生成主键ID\n     * \n     * @param article 要插入的文章对象\n     */
    @Insert("INSERT INTO article (title, content, category_id, view_count, author_id, create_time, update_time, status, is_hidden) " +
            "VALUES (#{title}, #{content}, #{categoryId}, #{viewCount}, #{authorId}, #{createTime}, #{updateTime}, #{status}, #{isHidden})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Article article);

    /**\n     * 更新文章信息\n     * 根据文章ID更新文章的标题、内容、分类ID、更新时间、状态和隐藏状态\n     * \n     * @param article 要更新的文章对象\n     */
    @Update("UPDATE article SET title = #{title}, content = #{content}, category_id = #{categoryId}, update_time = #{updateTime}, status = #{status}, is_hidden = #{isHidden} WHERE id = #{id}")
    void update(Article article);

    /**\n     * 根据ID删除文章\n     * \n     * @param id 要删除的文章ID\n     */
    @Delete("DELETE FROM article WHERE id = #{id}")
    void deleteById(@Param("id") Long id);

    /**\n     * 根据标题关键词搜索文章\n     * 通过LEFT JOIN连接用户表获取作者名称，只搜索已发布且未隐藏的文章，按创建时间倒序排列\n     * \n     * @param keyword 搜索关键词\n     * @return 包含关键词的文章列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.title LIKE CONCAT('%', #{keyword}, '%') AND a.status = 'PUBLISHED' AND (a.is_hidden IS NULL OR a.is_hidden = 0) ORDER BY a.create_time DESC")
    List<Article> searchByTitle(@Param("keyword") String keyword);
    
    /**\n     * 增加文章的浏览计数\n     * 将指定文章的浏览计数加1\n     * \n     * @param id 文章的唯一标识ID\n     */
    @Update("UPDATE article SET view_count = view_count + 1 WHERE id = #{id}")
    void increaseViewCount(@Param("id") Long id);
    
    /**\n     * 将指定分类的文章的分类ID更新为null\n     * 当删除分类时，将该分类下的文章的分类ID设置为null\n     * \n     * @param categoryId 要处理的分类ID\n     */
    @Update("UPDATE article SET category_id = NULL WHERE category_id = #{categoryId}")
    void updateCategoryToNull(@Param("categoryId") Long categoryId);

    /**\n     * 查询所有已发布的文章\n     * 通过LEFT JOIN连接用户表获取作者名称，按创建时间倒序排列\n     * \n     * @return 所有已发布文章的列表\n     */
    @Select("SELECT a.*, u.username as authorName FROM article a LEFT JOIN user u ON a.author_id = u.id WHERE a.status = 'PUBLISHED' ORDER BY a.create_time DESC")
    List<Article> findAllPublished();

    /**\n     * 切换文章的隐藏状态\n     * 如果当前为隐藏状态则改为未隐藏，如果当前为未隐藏状态则改为隐藏\n     * \n     * @param id 文章的唯一标识ID\n     */
    @Update("UPDATE article SET is_hidden = CASE WHEN is_hidden = 1 THEN 0 ELSE 1 END WHERE id = #{id}")
    void toggleHiddenStatus(@Param("id") Long id);
}