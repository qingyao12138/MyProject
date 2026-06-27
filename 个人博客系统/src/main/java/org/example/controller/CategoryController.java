package org.example.controller;

import org.example.entity.Category;
import org.example.service.CategoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/admin/category")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping("/list")
    public String list(Model model) {
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "分类管理");
        return "category-list";
    }

    @PostMapping("/save")
    public String save(Category category) {
        categoryService.saveOrUpdate(category);
        return "redirect:/admin/category/list";
    }

    @GetMapping("/delete/{id}")
    public String delete(@PathVariable("id") Long id) {
        categoryService.deleteById(id);
        return "redirect:/admin/category/list";
    }
}