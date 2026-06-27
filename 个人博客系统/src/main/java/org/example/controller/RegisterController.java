package org.example.controller;

import org.example.entity.User;
import org.example.service.UserService;
import org.example.service.CategoryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Date;

@Controller
public class RegisterController {

    private final UserService userService;
    private final CategoryService categoryService;
    
    @Value("${user.avatar.upload.path:uploads/avatars/}")
    private String avatarUploadPath;
    
    @Value("${user.avatar.access.path:/uploads/avatars/}")
    private String avatarAccessPath;

    public RegisterController(UserService userService, CategoryService categoryService) {
        this.userService = userService;
        this.categoryService = categoryService;
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("categories", categoryService.listAll());
        model.addAttribute("pageTitle", "注册 - 青遥个人博客系统");
        return "register";
    }

    @PostMapping("/register")
    public String doRegister(
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            @RequestParam("confirmPassword") String confirmPassword,
            @RequestParam("email") String email,
            @RequestParam(value = "avatar", required = false) MultipartFile avatarFile,
            HttpServletRequest request,
            HttpSession session,
            Model model) {

        // 验证密码一致性
        if (!password.equals(confirmPassword)) {
            model.addAttribute("errorMsg", "两次输入的密码不一致");
            model.addAttribute("username", username);
            model.addAttribute("email", email);
            model.addAttribute("categories", categoryService.listAll());
            model.addAttribute("pageTitle", "注册 - 青遥个人博客系统");
            return "register";
        }

        // 检查用户名是否为"admin"（保留给系统管理员）
        if ("admin".equals(username)) {
            model.addAttribute("errorMsg", "该用户名不可用");
            model.addAttribute("username", username);
            model.addAttribute("email", email);
            model.addAttribute("categories", categoryService.listAll());
            model.addAttribute("pageTitle", "注册 - 青遥个人博客系统");
            return "register";
        }

        // 检查用户名是否已存在
        if (userService.isUsernameExists(username)) {
            model.addAttribute("errorMsg", "用户名已存在");
            model.addAttribute("username", username);
            model.addAttribute("email", email);
            model.addAttribute("categories", categoryService.listAll());
            model.addAttribute("pageTitle", "注册 - 青遥个人博客系统");
            return "register";
        }

        // 创建用户对象
        User user = new User();
        user.setUsername(username);
        user.setPassword(password);
        user.setEmail(email);
        
        // 处理头像上传
        String avatarPath = "/uploads/avatars/admin_1450575459.jpg"; // 默认头像
        if (avatarFile != null && !avatarFile.isEmpty()) {
            try {
                // 生成文件名：用户名+密码哈希值
                String originalFilename = avatarFile.getOriginalFilename();
                String extension = "";
                if (originalFilename != null && originalFilename.contains(".")) {
                    extension = originalFilename.substring(originalFilename.lastIndexOf("."));
                }
                
                // 使用用户名和密码的哈希值生成文件名
                String passwordHash = String.valueOf(password.hashCode());
                String filename = username + "_" + passwordHash + extension;
                
                // 确保上传目录存在
                File dir = new File(avatarUploadPath);
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                
                // 保存文件到项目目录
                Path filePath = Paths.get(avatarUploadPath + filename);
                Files.write(filePath, avatarFile.getBytes());
                
                // 设置头像路径（用于网页访问）
                avatarPath = avatarAccessPath + filename;
            } catch (IOException e) {
                // 如果上传失败，使用默认头像
                avatarPath = "/uploads/avatars/admin_1450575459.jpg";
            }
        }
        
        user.setAvatar(avatarPath);
        user.setCreateTime(new Date());

        // 执行注册
        boolean success = userService.register(user);

        if (success) {
            model.addAttribute("successMsg", "注册成功，请登录");
            model.addAttribute("categories", categoryService.listAll());
            return "login";
        } else {
            model.addAttribute("errorMsg", "注册失败，请稍后重试");
            model.addAttribute("username", username);
            model.addAttribute("email", email);
            model.addAttribute("categories", categoryService.listAll());
            model.addAttribute("pageTitle", "注册 - 青遥个人博客系统");
            return "register";
        }
    }
}