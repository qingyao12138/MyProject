/**\n * 文章服务实现类\n * 实现了文章服务接口中的所有方法，处理文章的增删改查、搜索、统计等业务逻辑\n * 与数据库交互，通过ArticleMapper和CommentMapper进行数据操作\n */
package org.example.service.impl;

import org.example.entity.Article;
import org.example.mapper.ArticleMapper;
import org.example.mapper.CommentMapper;
import org.example.service.ArticleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ArticleServiceImpl implements ArticleService {
    private final ArticleMapper articleMapper;
    private final CommentMapper commentMapper;

    public ArticleServiceImpl(ArticleMapper articleMapper, CommentMapper commentMapper) {
        this.articleMapper = articleMapper;
        this.commentMapper = commentMapper;
    }

    @Override
    public Article getById(Long id) {
        return articleMapper.findById(id);
    }

    //获取所有文章
    @Override
    public List<Article> listAll() {
        return articleMapper.findAll();
    }
    @Override
    public List<Article> listAllForAdmin() {
        return articleMapper.findAllPublished();
    }
    @Override
    public List<Article> listPublishedByAuthorId(Long authorId) {
        return articleMapper.findPublishedByAuthorId(authorId);
    }
    @Override
    public List<Article> listByCategoryId(Long categoryId) {
        return articleMapper.findByCategoryId(categoryId);
    }

    @Override//获取最近文章
    public List<Article> listRecent(int limit) {
        return articleMapper.findRecent(limit);
    }
    


    @Override
    @Transactional//发文更新
    public void saveOrUpdate(Article article) {
        if (article.getId() == null) {
            if (article.getViewCount() == null) {
                article.setViewCount(0);
            }
            if (article.getStatus() == null) {
                article.setStatus("PUBLISHED");
            }
            articleMapper.insert(article);
        } else {
            Article existingArticle = articleMapper.findById(article.getId());
            if (existingArticle != null) {
                article.setCreateTime(existingArticle.getCreateTime());
                if (article.getStatus() == null) {
                    article.setStatus("PUBLISHED");
                }
            }
            articleMapper.update(article);
        }
    }

    @Override
    @Transactional
    public void deleteById(Long id) {
        commentMapper.deleteByArticleId(id);
        articleMapper.deleteById(id);
    }
    
    @Override
    @Transactional//显隐
    public void toggleHiddenStatus(Long id) {
        articleMapper.toggleHiddenStatus(id);
    }

    @Override//搜索
    public List<Article> search(String keyword) {
        return articleMapper.searchByTitle(keyword);
    }

    @Override
    @Transactional//计数
    public void increaseViewCount(Long id) {
        articleMapper.increaseViewCount(id);
    }
    
    @Override
    @Transactional//删分类改id
    public void updateArticlesCategoryToNull(Long categoryId) {
        articleMapper.updateCategoryToNull(categoryId);
    }
}