package org.example.service.impl;

import org.example.entity.Category;
import org.example.mapper.CategoryMapper;
import org.example.service.ArticleService;
import org.example.service.CategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class CategoryServiceImpl implements CategoryService {
    private final CategoryMapper categoryMapper;
    private final ArticleService articleService;

    public CategoryServiceImpl(CategoryMapper categoryMapper, ArticleService articleService) {
        this.categoryMapper = categoryMapper;
        this.articleService = articleService;
    }

    @Override//所有分类
    public List<Category> listAll() {
        return categoryMapper.findAll();
    }

    @Override//根据id获取分类
    public Category getById(Long id) {
        return categoryMapper.findById(id);
    }

    @Override
    @Transactional
    public void saveOrUpdate(Category category) {
        if (category.getId() == null) {
            categoryMapper.insert(category);
        } else {
            categoryMapper.update(category);
        }
    }

    @Override
    @Transactional
    public void deleteById(Long id) {
        articleService.updateArticlesCategoryToNull(id);
        categoryMapper.deleteById(id);
    }
}