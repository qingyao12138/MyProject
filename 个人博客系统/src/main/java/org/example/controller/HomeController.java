package org.example.controller;

import org.example.entity.Article;
import org.example.entity.Category;
import org.example.service.ArticleService;
import org.example.service.CategoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
public class HomeController {

    private final ArticleService articleService;
    private final CategoryService categoryService;

    public HomeController(ArticleService articleService, CategoryService categoryService) {
        this.articleService = articleService;
        this.categoryService = categoryService;
    }

    @GetMapping({"/", "/home"})
    public String home(Model model) {
        List<Article> articles = articleService.listRecent(10);
        List<Category> categories = categoryService.listAll();
        
        model.addAttribute("articles", articles != null ? articles : List.of());
        model.addAttribute("categories", categories != null ? categories : List.of());
        model.addAttribute("pageTitle", "青遥个人博客系统 - 首页");
        return "home";
    }

    /**
     * MyBatis 模糊查询文章搜索
     */
    @GetMapping("/search")
    public String search(@RequestParam("keyword") String keyword, Model model) {
        List<Article> articles = articleService.search(keyword);
        List<Category> categories = categoryService.listAll();
        
        model.addAttribute("articles", articles != null ? articles : List.of());
        model.addAttribute("categories", categories != null ? categories : List.of());
        model.addAttribute("keyword", keyword);
        model.addAttribute("pageTitle", "搜索：" + keyword);
        return "home";
    }
}