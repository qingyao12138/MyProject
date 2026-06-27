/**\n * 评论实体类\n * 用于表示系统中的评论对象，支持多级评论结构\n * 使用Lombok的@Data注解自动生成getter、setter、toString、equals、hashCode等方法\n */
package org.example.entity;

import lombok.Data;

import java.util.Date;
import java.util.List;

@Data
public class Comment {
    /**\n     * 评论的唯一标识ID\n     */
    private Long id;
    
    /**\n     * 关联的文章ID\n     */
    private Long articleId;
    
    /**\n     * 评论者昵称\n     */
    private String nickname;
    
    /**\n     * 评论内容\n     */
    private String content;
    
    /**\n     * 评论创建时间\n     */
    private Date createTime;
    
    /**\n     * 父评论ID，用于支持评论回复，null表示顶级评论\n     */
    private Long parentId; // 父评论ID，用于支持评论回复
    
    /**\n     * 评论层级，0表示顶级评论，大于0表示回复的层级\n     */
    private Integer level; // 评论层级
    
    /**\n     * 评论状态：PENDING(待审核), APPROVED(已通过), REJECTED(已拒绝)\n     */
    private String status; // 评论状态：PENDING(待审核), APPROVED(已通过), REJECTED(已拒绝)
    
    /**\n     * 子评论列表，用于构建嵌套评论结构\n     */
    private List<Comment> children; // 子评论列表
}