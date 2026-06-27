package org.example.controller;

import org.example.entity.Article;
import org.example.entity.Category;
import org.example.service.ArticleService;
import org.example.service.CategoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@Controller
public class CategoryArticleController {

    private final CategoryService categoryService;
    private final ArticleService articleService;

    public CategoryArticleController(CategoryService categoryService, ArticleService articleService) {
        this.categoryService = categoryService;
        this.articleService = articleService;
    }

    @GetMapping("/category/{id}")
    public String listArticlesByCategory(@PathVariable("id") Long categoryId, Model model) {
        Category category = categoryService.getById(categoryId);
        if (category == null) {
            model.addAttribute("message", "分类不存在");
            model.addAttribute("pageTitle", "错误");
            return "error";
        }
        
        List<Article> articles = articleService.listByCategoryId(categoryId);
        List<Category> allCategories = categoryService.listAll();
        
        model.addAttribute("category", category);
        model.addAttribute("articles", articles != null ? articles : List.of());
        model.addAttribute("categories", allCategories != null ? allCategories : List.of());
        model.addAttribute("pageTitle", "分类：" + category.getName());
        return "category-articles";
    }
    
    @GetMapping("/category/all")
    public String listAllCategories(Model model) {
        List<Category> allCategories = categoryService.listAll();
        
        model.addAttribute("categories", allCategories != null ? allCategories : List.of());
        model.addAttribute("pageTitle", "所有分类");
        return "category-all";
    }
}