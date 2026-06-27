package org.example.controller;

import org.example.entity.User;
import org.example.service.UserService;
import org.example.service.CategoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpSession;
import java.util.List;

@Controller
@RequestMapping("/admin")
public class UserController {

    private final UserService userService;
    private final CategoryService categoryService;

    public UserController(UserService userService, CategoryService categoryService) {
        this.userService = userService;
        this.categoryService = categoryService;
    }

    @GetMapping("/center")
    public String center(HttpSession session, Model model) {
        User user = (User) session.getAttribute("currentUser");
        model.addAttribute("user", user);
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "个人中心");
        return "user-center";
    }

    @GetMapping("/user/delete")
    public String deleteUser(HttpSession session, Model model) {
        User user = (User) session.getAttribute("currentUser");
        if (user != null) {
            // 删除用户
            userService.deleteUser(user.getId());
            
            // 清除会话
            session.invalidate();
            
            model.addAttribute("successMsg", "账号已成功注销");
            return "redirect:/login";
        }
        
        return "redirect:/login";
    }
    
    // 用户管理列表页面
    @GetMapping("/user/list")
    public String listUsers(Model model, HttpSession session) {
        User currentUser = (User) session.getAttribute("currentUser");
        // 检查是否为管理员
        if (currentUser == null || !currentUser.isAdmin()) {
            return "redirect:/login";
        }
        
        List<User> users = userService.listAllUsers();
        model.addAttribute("users", users);
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "用户管理");
        return "user-list";
    }
    
    // 删除指定用户（管理员功能）
    @GetMapping("/user/delete/{id}")
    public String deleteUserById(@PathVariable("id") Long id, HttpSession session, Model model) {
        User currentUser = (User) session.getAttribute("currentUser");
        // 检查是否为管理员
        if (currentUser == null || !currentUser.isAdmin()) {
            return "redirect:/login";
        }
        
        // 确保管理员不能删除自己
        if (currentUser.getId().equals(id)) {
            model.addAttribute("errorMsg", "不能删除自己的账户");
            return "redirect:/admin/user/list";
        }
        
        userService.deleteUser(id);
        return "redirect:/admin/user/list";
    }
}