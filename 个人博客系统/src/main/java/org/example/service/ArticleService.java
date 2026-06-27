/**\n * 文章服务接口\n * 定义了文章相关的业务操作方法，包括文章的增删改查、搜索、统计等功能\n */
package org.example.service;

import org.example.entity.Article;

import java.util.List;

public interface ArticleService {

    /**\n     * 根据ID获取文章信息\n     * \n     * @param id 文章的唯一标识ID\n     * @return 对应ID的文章对象，如果不存在则返回null\n     */
    Article getById(Long id);

    /**\n     * 获取所有文章（不包括隐藏的文章）\n     * \n     * @return 所有已发布的文章列表\n     */
    List<Article> listAll();
    
    /**\n     * 获取所有文章（包括隐藏的文章），仅用于管理员访问\n     * \n     * @return 所有文章列表，包括已发布和已隐藏的文章\n     */
    List<Article> listAllForAdmin();

    /**\n     * 获取最近发布的文章\n     * \n     * @param limit 要返回的文章数量限制\n     * @return 最近发布的文章列表\n     */
    List<Article> listRecent(int limit);
    
    /**\n     * 根据分类ID获取文章列表\n     * \n     * @param categoryId 分类的唯一标识ID\n     * @return 属于指定分类的所有文章列表\n     */
    List<Article> listByCategoryId(Long categoryId);
    
    /**\n     * 根据作者ID获取已发布且未隐藏的文章列表\n     * \n     * @param authorId 作者的唯一标识ID\n     * @return 指定作者的已发布且未隐藏的文章列表\n     */
    List<Article> listPublishedByAuthorId(Long authorId);

    /**\n     * 保存或更新文章\n     * \n     * @param article 要保存或更新的文章对象\n     */
    void saveOrUpdate(Article article);

    /**\n     * 根据ID删除文章\n     * \n     * @param id 要删除的文章ID\n     */
    void deleteById(Long id);
    
    /**\n     * 切换文章的隐藏状态\n     * \n     * @param id 文章的唯一标识ID\n     */
    void toggleHiddenStatus(Long id); // 切换文章隐藏状态

    /**\n     * 根据关键词搜索文章\n     * \n     * @param keyword 搜索关键词\n     * @return 包含关键词的文章列表\n     */
    List<Article> search(String keyword);

    /**\n     * 增加文章的浏览计数\n     * \n     * @param id 文章的唯一标识ID\n     */
    void increaseViewCount(Long id);
    
    /**\n     * 将指定分类的文章的分类ID更新为null\n     * 当删除分类时，将该分类下的文章的分类ID设置为null\n     * \n     * @param categoryId 要处理的分类ID\n     */
    void updateArticlesCategoryToNull(Long categoryId); // 将指定分类的文章的分类ID更新为null
}