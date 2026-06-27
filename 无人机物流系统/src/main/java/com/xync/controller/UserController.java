package com.xync.controller;

import com.xync.constant.SystemConstants;
import com.xync.pojo.Drone;
import com.xync.pojo.User;
import com.xync.pojo.Waybill;
import com.xync.pojo.WaybillComment;
import com.xync.service.UserService;
import com.xync.service.WaybillCommentService;
import com.xync.service.WaybillService;
import com.xync.service.VoiceCommandService;
import com.xync.util.ValidationUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户端控制器
 * 
 * 功能模块：
 * 1. 用户登录/注册/登出
 * 2. 个人信息管理
 * 3. 运单评价系统
 * 4. 语音控制（拍照/录像）
 * 5. 手机定位查看
 */
@Controller
public class UserController {

    private static final Logger logger = LoggerFactory.getLogger(UserController.class);

    @Autowired
    private UserService userService;
    @Autowired
    private WaybillCommentService waybillCommentService;
    @Autowired
    private WaybillService waybillService;
    @Autowired
    private VoiceCommandService voiceCommandService;
    @Autowired
    private com.xync.service.AdminService adminService;
    @Autowired
    private com.xync.service.VerificationCodeService verificationCodeService;

    // ========== 登录相关 ==========
    
    /**
     * 跳转到登录页面
     */
    @GetMapping("/login")
    public String toLogin() {
        return "login";
    }
    
    /**
     * 用户登录处理
     * @param username 用户名
     * @param password 密码
     * @param role 选择的角色（user/admin）
     * @param model 模型对象
     * @param session HTTP会话
     * @return 重定向到对应首页或返回登录页
     */
    @PostMapping("/login")
    public String login(
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            @RequestParam("role") String role,
            Model model,
            HttpSession session
    ) {
        // 1. 验证账号密码
        User user = userService.login(username, password);

        if (user == null) {
            model.addAttribute("msg", "账号/密码错误或账号禁用！");
            return "login";
        }

        // 2. 严格校验：选择的角色必须与数据库role_id完全匹配（1=普通用户，2=管理员）
        Integer userRoleId = user.getRoleId();
        if ("admin".equals(role)) {
            // 选择管理员登录 → 必须是role_id=2的管理员
            if (userRoleId == null || !userRoleId.equals(SystemConstants.ROLE_ADMIN)) {
                model.addAttribute("msg", "无管理员权限！请使用普通用户身份登录");
                return "login";
            }
        } else if ("user".equals(role)) {
            // 选择普通用户登录 → 必须是role_id=1的普通用户（禁止管理员用普通用户身份登录）
            if (userRoleId != null && userRoleId.equals(SystemConstants.ROLE_ADMIN)) {
                model.addAttribute("msg", "管理员账户请使用管理员身份登录！");
                return "login";
            }
        }

        // 3. 登录成功，保存用户信息到 session
        session.setAttribute("loginUser", user);

        // 4. 根据实际 roleId 跳转
        if (userRoleId.equals(SystemConstants.ROLE_ADMIN)) {
            return "redirect:/admin/index";
        } else {
            return "redirect:/user/firstindex";

    }
    }
    /**
     * 用户登出
     */
    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }

    /**
     * 用户首页（首次访问）
     */
    @GetMapping("/user/firstindex")
    public String firstIndex(HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        return "user/firstindex";
    }

    /**
     * 用户主页
     */
    @GetMapping("/user/index")
    public String userIndex(HttpSession session) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        return "user/index";
    }

    // ========== 注册相关 ==========
    
    /**
     * 跳转到注册页面
     */
    @GetMapping("/toRegister")
    public String toRegister() {
        return "user/register";
    }

    /**
     * 用户注册处理
     * @param username 用户名（不能包含汉字）
     * @param password 密码（至少6位）
     * @param phone 手机号（11位）
     * @param email 邮箱（必填）
     * @param verificationCode 验证码（必填）
     * @param address 地址（可选）
     * @param model 模型对象
     * @return 注册页面
     */
    @PostMapping("/user/register")
    public String register(
            @RequestParam("username") String username,
            @RequestParam("password") String password,
            @RequestParam("phone") String phone,
            @RequestParam("email") String email,
            @RequestParam("verificationCode") String verificationCode,
            @RequestParam(value = "address", required = false) String address,
            Model model
    ) {
        // 验证用户名（不能包含汉字）
        if (!ValidationUtils.isValidUsername(username)) {
            model.addAttribute("msg", "注册失败：用户名不能包含汉字！");
            return "user/register";
        }

        // 验证密码长度
        if (!ValidationUtils.isValidPassword(password)) {
            model.addAttribute("msg", "注册失败：密码长度不能少于6位！");
            return "user/register";
        }

        // 验证手机号格式
        if (!ValidationUtils.isValidPhone(phone)) {
            model.addAttribute("msg", "注册失败：请输入正确的11位手机号！");
            return "user/register";
        }

        // 验证邮箱格式
        if (!ValidationUtils.isValidEmail(email)) {
            model.addAttribute("msg", "注册失败：请输入正确的邮箱地址！");
            return "user/register";
        }

        // 验证验证码
        if (!verificationCodeService.verifyCode(email, verificationCode)) {
            model.addAttribute("msg", "注册失败：验证码错误或已过期！");
            return "user/register";
        }

        if (userService.checkUsername(username)) {
            model.addAttribute("msg", "注册失败：用户名已存在！");
            return "user/register";
        }

        if (userService.checkPhoneExists(phone)) {
            model.addAttribute("msg", "注册失败：该手机号已被注册！");
            return "user/register";
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(password); // 密码会在 Service 层自动加密
        user.setPhone(phone);
        user.setEmail(email);
        user.setAddress(address == null ? "" : address);
        user.setRoleId(SystemConstants.ROLE_USER);

        if (userService.register(user)) {
            model.addAttribute("successMsg", "注册成功！即将跳转到登录界面");
            return "user/register";
        } else {
            model.addAttribute("msg", "注册失败：系统异常，请重试！");
            return "user/register";
        }
    }

    /**
     * AJAX检查用户名是否可用
     */
    @GetMapping("/user/checkUsername")
    @ResponseBody
    public Map<String, Boolean> checkUsername(@RequestParam("username") String username) {
        Map<String, Boolean> result = new HashMap<>();
        boolean exists = userService.checkUsername(username);
        result.put("exists", exists);
        return result;
    }

    /**
     * AJAX发送验证码到邮箱
     */
    @PostMapping("/user/sendVerificationCode")
    @ResponseBody
    public Map<String, Object> sendVerificationCode(@RequestParam("email") String email) {
        Map<String, Object> result = new HashMap<>();
        
        // 验证邮箱格式（使用工具类）
        if (!ValidationUtils.isValidEmail(email)) {
            result.put("success", false);
            result.put("message", "请输入正确的邮箱地址");
            return result;
        }
        
        boolean success = verificationCodeService.sendVerificationCode(email);
        
        if (success) {
            result.put("success", true);
            result.put("message", "验证码已发送到您的邮箱，请查收");
        } else {
            result.put("success", false);
            result.put("message", "验证码发送失败，请稍后重试");
        }
        
        return result;
    }

    // ========== 忘记密码相关 ==========
    
    /**
     * 跳转到忘记密码页面
     */
    @GetMapping("/toForgotPassword")
    public String toForgotPassword() {
        return "user/forgotPassword";
    }

    /**
     * 跳转到重置密码页面
     * @param email 邮箱
     * @param code 验证码
     * @param model 模型对象
     * @return 重置密码页面
     */
    @PostMapping("/user/verifyForgotPassword")
    public String verifyForgotPassword(
            @RequestParam("email") String email,
            @RequestParam("code") String code,
            Model model
    ) {
        // 验证邮箱格式（使用工具类）
        if (!ValidationUtils.isValidEmail(email)) {
            model.addAttribute("msg", "请输入正确的邮箱地址！");
            return "user/forgotPassword";
        }

        // 验证验证码
        if (!verificationCodeService.verifyCode(email, code)) {
            model.addAttribute("msg", "验证码错误或已过期！");
            return "user/forgotPassword";
        }

        // 验证邮箱是否存在
        User user = userService.getUserByEmail(email);
        if (user == null) {
            model.addAttribute("msg", "该邮箱未注册，请先注册账号！");
            return "user/forgotPassword";
        }

        // 验证成功，跳转到重置密码页面
        model.addAttribute("email", email);
        return "user/resetPassword";
    }

    /**
     * 重置密码
     * @param email 邮箱
     * @param newPwd 新密码
     * @param confirmPwd 确认密码
     * @param model 模型对象
     * @return 重置密码页面
     */
    @PostMapping("/user/resetPassword")
    public String resetPassword(
            @RequestParam("email") String email,
            @RequestParam("newPwd") String newPwd,
            @RequestParam("confirmPwd") String confirmPwd,
            Model model
    ) {
        // 验证邮箱格式（使用工具类）
        if (!ValidationUtils.isValidEmail(email)) {
            model.addAttribute("msg", "邮箱地址无效！");
            model.addAttribute("email", email);
            return "user/resetPassword";
        }

        // 验证密码长度（使用工具类）
        if (!ValidationUtils.isValidPassword(newPwd)) {
            model.addAttribute("msg", "新密码长度不能少于6位！");
            model.addAttribute("email", email);
            return "user/resetPassword";
        }

        // 验证两次密码是否一致
        if (!newPwd.equals(confirmPwd)) {
            model.addAttribute("msg", "两次输入的密码不一致！");
            model.addAttribute("email", email);
            return "user/resetPassword";
        }

        // 查询用户
        User user = userService.getUserByEmail(email);
        if (user == null) {
            model.addAttribute("msg", "用户不存在！");
            model.addAttribute("email", email);
            return "user/resetPassword";
        }

        // 更新密码（Service层会自动加密）
        user.setPassword(newPwd);
        boolean success = userService.updateUser(user);

        if (success) {
            model.addAttribute("successMsg", "密码重置成功！即将跳转到登录页面");
            model.addAttribute("email", email);
            return "user/resetPassword";
        } else {
            model.addAttribute("msg", "密码重置失败，请重试！");
            model.addAttribute("email", email);
            return "user/resetPassword";
        }
    }

    // ========== 个人信息修改 ==========
    
    /**
     * 跳转到个人信息编辑页面
     */
    @GetMapping("/user/toEditInfo")
    public String toEditInfo(HttpSession session, Model model) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        User user = userService.findById(loginUser.getId());
        model.addAttribute("user", user);
        return "user/editInfo";
    }

    /**
     * 跳转到语音控制页面
     */
    @GetMapping("/user/voiceControl")
    public String toVoiceControl(HttpSession session, Model model) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        return "user/voiceControl";
    }

    /**
     * 用户端语音指令执行接口（仅支持拍照和录像）
     */
    @PostMapping("/user/voice/execute")
    @ResponseBody
    public Map<String, Object> executeUserVoiceCommand(
            @RequestParam("commandText") String commandText,
            @RequestParam(value = "droneId", required = false) Integer droneId,
            HttpSession session) {

        Map<String, Object> result = new HashMap<>();

        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            result.put("success", false);
            result.put("message", "请先登录");
            return result;
        }

        // 验证用户权限：只允许拍照和录像指令
        if (!isValidUserCommand(commandText)) {
            result.put("success", false);
            result.put("message", "抱歉，用户只能使用\"拍照\"和\"录像\"指令");
            return result;
        }

        try {
            // 调用服务层执行指令
            String executeResult = voiceCommandService.executeCommandWithDrone(
                commandText, 
                loginUser.getId(), 
                droneId != null ? droneId : 1
            );

            result.put("success", true);
            result.put("message", executeResult);

        } catch (Exception e) {
            logger.error("用户语音指令执行失败", e);
            result.put("success", false);
            result.put("message", "指令执行失败：" + e.getMessage());
        }

        return result;
    }

    /**
     * 验证用户指令是否合法（仅允许拍照和录像）
     */
    private boolean isValidUserCommand(String commandText) {
        if (commandText == null || commandText.trim().isEmpty()) {
            return false;
        }
        // 只允许拍照和录像指令
        return commandText.contains("拍照") || 
               commandText.contains("录像") || 
               commandText.contains("开始录像") || 
               commandText.contains("停止录像");
    }
    
    /**
     * SHA-256 密码加密（与 UserServiceImpl 保持一致）
     */
    private String encryptPassword(String password) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes("UTF-8"));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            logger.error("密码加密失败", e);
            throw new RuntimeException("密码加密失败", e);
        }
    }

    /**
     * 提交个人信息修改（手机号、密码）
     * @param phone 新手机号
     * @param oldPwd 原密码（修改密码时必填）
     * @param newPwd 新密码
     * @param confirmPwd 确认新密码
     * @param session HTTP会话
     * @param model 模型对象
     * @return 编辑信息页面
     */
    @PostMapping("/user/editInfo")
    public String editInfo(
            @RequestParam("phone") String phone,
            @RequestParam(value = "oldPwd", required = false) String oldPwd,
            @RequestParam(value = "newPwd", required = false) String newPwd,
            @RequestParam(value = "confirmPwd", required = false) String confirmPwd,
            HttpSession session,
            Model model
    ) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }

        // 获取数据库最新用户信息
        User currentUser = userService.findById(loginUser.getId());

        // ========== 1. 手机号校验（使用工具类） ==========
        if (!ValidationUtils.isValidPhone(phone)) {
            model.addAttribute("msg", "请输入正确的11位手机号！");
            model.addAttribute("user", currentUser);
            return "user/editInfo";
        }

        if (!phone.equals(currentUser.getPhone())) {
            if (userService.checkPhoneExists(phone)) {
                model.addAttribute("msg", "该手机号已被注册，请使用其他手机号！");
                model.addAttribute("user", currentUser);
                return "user/editInfo";
            }
        }

        // ========== 2. 密码校验（仅当填写新密码时） ==========
        if (StringUtils.isNotBlank(newPwd)) {
            if (StringUtils.isBlank(oldPwd)) {
                model.addAttribute("msg", "修改密码必须填写原密码！");
                model.addAttribute("user", currentUser);
                return "user/editInfo";
            }

            // 验证原密码（数据库存储的是 SHA-256 哈希值，需要先加密再对比）
            String encryptedOldPwd = encryptPassword(oldPwd);
            if (!encryptedOldPwd.equals(currentUser.getPassword())) {
                model.addAttribute("msg", "原密码错误，请重新输入！");
                model.addAttribute("user", currentUser);
                return "user/editInfo";
            }

            // 验证密码长度（使用工具类）
            if (!ValidationUtils.isValidPassword(newPwd)) {
                model.addAttribute("msg", "新密码长度不能少于6位！");
                model.addAttribute("user", currentUser);
                return "user/editInfo";
            }

            if (!newPwd.equals(confirmPwd)) {
                model.addAttribute("msg", "两次输入的新密码不一致！");
                model.addAttribute("user", currentUser);
                return "user/editInfo";
            }

            // 明文设置新密码
            currentUser.setPassword(newPwd);
        }

        // ========== 3. 更新手机号 ==========
        currentUser.setPhone(phone);

        // ========== 4. 执行更新（调用正确的updateUser方法） ==========
        boolean success = userService.updateUser(currentUser);

        if (success) {
            // 更新session中的用户信息
            session.setAttribute("loginUser", userService.findById(loginUser.getId()));
            model.addAttribute("successMsg", "修改成功！");
        } else {
            model.addAttribute("msg", "修改失败，请重试！");
        }

        // 回显最新用户信息
        model.addAttribute("user", userService.findById(loginUser.getId()));
        return "user/editInfo";
    }
    
    // ========== 评价相关接口 ==========
    
    /**
     * AJAX获取用户的运单列表（用于评价）
     */
    @GetMapping("/user/getMyWaybills")
    @ResponseBody
    public Map<String, Object> getMyWaybills(HttpSession session) {
        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");

        if (loginUser == null) {
            result.put("success", false);
            result.put("msg", "请先登录");
            return result;
        }

        try {
            List<Waybill> waybills = waybillService.getMyWaybills(loginUser.getId());

            // 为每个运单添加是否已评价的标记
            if (waybills != null) {
                for (Waybill waybill : waybills) {
                    boolean hasComment = waybillCommentService.hasUserCommented(loginUser.getId(), waybill.getId());
                    // 使用反射或 Map 添加属性
                    waybill.setRemark(hasComment ? "已评价" : ""); // 使用 remark 字段标记
                }
            }

            result.put("success", true);
            result.put("waybills", waybills);
        } catch (Exception e) {
            e.printStackTrace();
            result.put("success", false);
            result.put("msg", "获取运单失败：" + e.getMessage());
        }
        return result;
    }


    /**
     * 跳转到众人评价页面（支持筛选）
     * @param rating 星级筛选（可选）
     * @param keyword 关键词搜索（可选）
     * @param onlyMy 是否只看我的评论
     */
    @GetMapping("/user/toComments")
    public String toComments(HttpSession session, Model model,
                             @RequestParam(value = "rating", required = false) Integer rating,
                             @RequestParam(value = "keyword", required = false) String keyword,
                             @RequestParam(value = "onlyMy", required = false) Boolean onlyMy) {
        User loginUser = (User) session.getAttribute("loginUser");
        if (loginUser == null) {
            return "redirect:/login";
        }
        // 获取所有评价 (支持按星级、搜索、我的评论筛选)
        model.addAttribute("comments", waybillCommentService.getAllComments(rating, keyword, loginUser.getId(), onlyMy));
        model.addAttribute("currentKeyword", keyword);
        model.addAttribute("currentOnlyMy", onlyMy);
        return "user/comments";
    }

    /**
     * AJAX获取所有评价（支持按星级、关键词、我的评论筛选）
     */
    @GetMapping("/user/getComments")
    @ResponseBody
    public Map<String, Object> getComments(
            @RequestParam(value = "rating", required = false) Integer rating,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "onlyMy", required = false) Boolean onlyMy,
            HttpSession session
    ) {
        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");
        Integer currentUserId = loginUser != null ? loginUser.getId() : null;

        List<WaybillComment> comments = waybillCommentService.getAllComments(rating, keyword, currentUserId, onlyMy);
        result.put("success", true);
        result.put("comments", comments);
        return result;
    }

    /**
     * AJAX添加评价
     */
    @PostMapping("/user/addComment")
    @ResponseBody
    public Map<String, Object> addComment(
            @RequestParam("waybillId") Integer waybillId,
            @RequestParam("rating") Integer rating,
            @RequestParam("content") String content,
            HttpSession session
    ) {
        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");

        if (loginUser == null) {
            result.put("success", false);
            result.put("msg", "请先登录");
            return result;
        }

        // 检查是否已评价
        if (waybillCommentService.hasUserCommented(loginUser.getId(), waybillId)) {
            result.put("success", false);
            result.put("msg", "您已对该订单评价过，不能重复评价");
            return result;
        }

        WaybillComment comment = new WaybillComment();
        comment.setWaybillId(waybillId);
        comment.setUserId(loginUser.getId());
        comment.setUsername(loginUser.getUsername());
        comment.setRating(rating);
        comment.setContent(content);

        boolean success = waybillCommentService.addComment(comment);
        if (success) {
            result.put("success", true);
            result.put("msg", "评价成功");
        } else {
            result.put("success", false);
            result.put("msg", "评价失败，请重试");
        }
        return result;
    }

    /**
     * AJAX回复评价
     */
    @PostMapping("/user/replyComment")
    @ResponseBody
    public Map<String, Object> replyComment(
            @RequestParam("commentId") Integer commentId,
            @RequestParam("replyContent") String replyContent,
            HttpSession session
    ) {
        Map<String, Object> result = new HashMap<>();
        User loginUser = (User) session.getAttribute("loginUser");

        if (loginUser == null) {
            result.put("success", false);
            result.put("msg", "请先登录");
            return result;
        }

        boolean success = waybillCommentService.replyComment(
                commentId, replyContent, loginUser.getId(), loginUser.getUsername()
        );

        if (success) {
            result.put("success", true);
            result.put("msg", "回复成功");
        } else {
            result.put("success", false);
            result.put("msg", "回复失败，请重试");
        }
        return result;
    }
    
    // ========== 手机定位相关 ==========
    
    /**
     * 跳转到手机定位页面（免登录）
     * @param droneId 无人机 ID，默认为 1
     */
    @GetMapping("/mobileLocation")
    public String toMobileLocation(@RequestParam(value = "droneId", required = false, defaultValue = "1") Integer droneId, Model model) {
        // 查询所有可用的无人机列表
        List<Drone> availableDrones = adminService.findAllDrones();
        
        model.addAttribute("droneId", droneId);
        model.addAttribute("availableDrones", availableDrones);
        return "user/mobileLocation";
    }
    
    /**
     * AJAX获取无人机位置信息（普通用户也可访问，用于查看运单轨迹）
     * @param id 无人机 ID
     */
    @GetMapping("/droneLocation/{id}")
    @ResponseBody
    public Map<String, Object> getDroneLocation(@PathVariable("id") Integer id) {
        // 委托给 AdminController 的统一方法处理，避免代码重复
        return adminService.getDroneLocationInfo(id);
    }
}