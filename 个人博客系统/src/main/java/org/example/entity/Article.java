/**\n * 文章实体类\n * 用于表示系统中的文章对象，包含文章的基本信息、作者信息、状态信息等\n * 使用Lombok的@Data注解自动生成getter、setter、toString、equals、hashCode等方法\n */
package org.example.entity;

import lombok.Data;

import java.util.Date;

@Data
public class Article {
    /**\n     * 文章的唯一标识ID\n     */
    private Long id;
    
    /**\n     * 文章标题\n     */
    private String title;
    
    /**\n     * 文章内容\n     */
    private String content;
    
    /**\n     * 分类ID，关联到分类表\n     */
    private Long categoryId;
    
    // 移除标签字段 private String tags;
    /**\n     * 文章浏览次数\n     */
    private Integer viewCount;
    
    /**\n     * 作者ID，关联到用户表\n     */
    private Long authorId;
    
    /**\n     * 文章创建时间\n     */
    private Date createTime;
    
    /**\n     * 文章更新时间\n     */
    private Date updateTime;
    
    /**\n     * 文章状态：PUBLISHED(已发布)等\n     */
    private String status; // 文章状态：PUBLISHED(已发布)
    
    /**\n     * 是否隐藏：0-未隐藏, 1-隐藏\n     */
    private Integer isHidden; // 是否隐藏：0-未隐藏, 1-隐藏
    
    /**\n     * 作者名称，用于显示\n     */
    private String authorName; // 作者名称

}