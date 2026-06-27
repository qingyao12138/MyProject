package org.example.demo0.controller;

import jakarta.servlet.http.HttpSession;
import org.example.demo0.entity.User;
import org.example.demo0.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.HashMap;
import java.util.Map;

@Controller
public class LoginController {

    @Autowired
    private UserService userService;

    @GetMapping("/login")
    public String showLoginPage() {
        return "login";
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> processLogin(@RequestParam String id,
                                                             @RequestParam String password,
                                                             HttpSession session) {
        User user = userService.login(id, password);
        Map<String, Object> response = new HashMap<>();
        if (user != null) {
            session.setAttribute("loginUser", user);
            response.put("success", true);
            response.put("message", "登录成功");
            return ResponseEntity.ok(response);
        }
        response.put("success", false);
        response.put("message", "用户名或密码错误");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
    }
}
