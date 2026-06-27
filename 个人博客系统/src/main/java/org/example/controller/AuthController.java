package org.example.controller;

import org.example.entity.User;
import org.example.service.UserService;
import org.example.service.CategoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpSession;

@Controller
public class AuthController {

    private final UserService userService;
    private final CategoryService categoryService;

    public AuthController(UserService userService, CategoryService categoryService) {
        this.userService = userService;
        this.categoryService = categoryService;
    }

    @GetMapping("/login")
    public String loginPage(Model model) {
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "登录 - 青遥个人博客系统");
        return "login";
    }

    @PostMapping("/login")
    public String doLogin(@RequestParam("username") String username,
                          @RequestParam("password") String password,
                          HttpSession session,
                          Model model) {
        User user = userService.login(username, password);
        if (user == null) {
            model.addAttribute("errorMsg", "用户名或密码错误");
            model.addAttribute("categories", categoryService.listAll());
            model.addAttribute("pageTitle", "登录 - 青遥个人博客系统");
            return "login";
        }
        session.setAttribute("currentUser", user);
        return "redirect:/admin/center";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }
}