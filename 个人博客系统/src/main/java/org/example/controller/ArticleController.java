package org.example.controller;
import org.example.entity.Article;
import org.example.entity.Category;
import org.example.entity.Comment;
import org.example.entity.User;
import org.example.service.ArticleService;
import org.example.service.CategoryService;
import org.example.service.CommentService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpSession;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Collectors;

@Controller
public class ArticleController {

    private final ArticleService articleService;
    private final CategoryService categoryService;
    private final CommentService commentService;
    public ArticleController(ArticleService articleService, CategoryService categoryService, CommentService commentService) {
        this.articleService = articleService;
        this.categoryService = categoryService;
        this.commentService = commentService;
    }

    /**
     * 文章详情页面处理方法
     * 根据文章ID获取文章详情，并处理评论的分页显示和嵌套结构
     *
     * @param id 文章的唯一标识ID
     * @param model 用于向视图传递数据的模型对象
     * @param pageNum 当前页码，默认为第1页
     * @return 返回文章详情页面的视图名称
     */
    @GetMapping("/article/{id}")
    public String detail(@PathVariable("id") Long id, Model model, @RequestParam(defaultValue = "1") int pageNum) {
        Article article = articleService.getById(id);
        if (article == null) {
            model.addAttribute("message", "文章不存在");
            model.addAttribute("pageTitle", "错误");
            return "error";
        }
        articleService.increaseViewCount(id);
        List<Comment> allComments = commentService.listByArticleId(id);
        List<Comment> nestedComments = commentService.buildNestedComments(allComments);
        List<Category> categories = categoryService.listAll();
        int pageSize = 10;
        int totalComments = commentService.countByArticleId(id);
        int totalPages = (int) Math.ceil((double) totalComments / pageSize);
        List<Comment> allTopLevelComments = allComments.stream()
                .filter(comment -> comment.getParentId() == null || comment.getParentId() == 0)
                .toList();
        int totalTopLevelComments = allTopLevelComments.size();
        int totalTopLevelPages = (int) Math.ceil((double) totalTopLevelComments / pageSize);
        int startIndex = (pageNum - 1) * pageSize;
        if (startIndex < 0) startIndex = 0;
        if (startIndex >= allTopLevelComments.size()) startIndex = Math.max(0, allTopLevelComments.size() - 1);
        int endIndex = Math.min(startIndex + pageSize, allTopLevelComments.size());
        List<Comment> pagedTopLevelComments = allTopLevelComments.subList(startIndex, endIndex);
        Map<Long, Integer> replyCounts = new HashMap<>();
        for (Comment comment : allComments) {
            if (comment.getParentId() != null && comment.getParentId() != 0) {
                Long parentId = comment.getParentId();
                replyCounts.put(parentId, replyCounts.getOrDefault(parentId, 0) + 1);
            }
        }
        Map<Long, List<Comment>> commentsByParent = allComments.stream()
                .collect(Collectors.groupingBy(
                    comment -> comment.getParentId() != null ? comment.getParentId() : 0L
                ));
        model.addAttribute("commentsByParent", commentsByParent);

        model.addAttribute("article", article);
        model.addAttribute("comments", allComments);
        model.addAttribute("allComments", pagedTopLevelComments);
        model.addAttribute("nestedComments", nestedComments);
        model.addAttribute("currentPage", pageNum);
        model.addAttribute("totalPages", totalTopLevelPages);
        model.addAttribute("totalComments", totalTopLevelComments);
        model.addAttribute("categories", categories);
        model.addAttribute("replyCounts", replyCounts);
        model.addAttribute("pageTitle", article.getTitle());
        return "article-detail";
    }

    /**
     * 文章列表页面处理方法
     * 根据用户角色显示不同的文章列表：管理员重定向到管理页面，普通用户显示自己的文章
     * @param model 用于向视图传递数据的模型对象
     * @param session HTTP会话对象，用于获取当前登录用户信息
     * @return 返回文章列表页面的视图名称
     */
    @GetMapping("/admin/article/list")
    public String userList(Model model, HttpSession session) {
        // 从会话中获取当前登录用户
        User user = (User) session.getAttribute("currentUser");
        // 获取所有分类信息，用于页面显示
        List<Category> categories = categoryService.listAll();
        
        if (user != null) {
            if (user.isAdmin()) {
                // 如果是管理员，重定向到文章管理页面
                return "redirect:/admin/articles/manage";
            } else {
                // 普通用户只显示自己的已发布且未隐藏的文章
                List<Article> articles = articleService.listPublishedByAuthorId(user.getId());
                model.addAttribute("articles", articles);
            }
        } else {
            // 如果用户未登录，返回空的文章列表
            model.addAttribute("articles", List.of());
        }
        
        // 将分类信息添加到模型中
        model.addAttribute("categories", categories);
        // 设置页面标题
        model.addAttribute("pageTitle", "我的文章");
        // 返回文章列表页面的视图名称
        return "article-list";
    }
    
    /**
     * 管理员文章管理页面处理方法
     * 仅管理员可以访问，显示所有文章（包括隐藏的文章）
     * 
     * @param model 用于向视图传递数据的模型对象
     * @param session HTTP会话对象，用于获取当前登录用户信息
     * @return 返回管理员文章管理页面的视图名称
     */
    @GetMapping("/admin/articles/manage")
    public String adminManageList(Model model, HttpSession session) {
        // 从会话中获取当前登录用户
        User user = (User) session.getAttribute("currentUser");
        // 声明文章列表变量
        List<Article> articles;
        // 获取所有分类信息，用于页面显示
        List<Category> categories = categoryService.listAll();
        
        if (user != null && user.isAdmin()) {
            // 管理员查看所有文章（包括隐藏的）
            articles = articleService.listAllForAdmin();
        } else {
            // 非管理员重定向到错误页面
            model.addAttribute("message", "您没有权限访问此页面");
            model.addAttribute("pageTitle", "无权限");
            return "error";
        }
        
        // 将文章列表添加到模型中
        model.addAttribute("articles", articles);
        // 将分类信息添加到模型中
        model.addAttribute("categories", categories);
        // 设置页面标题
        model.addAttribute("pageTitle", "文章管理");
        // 返回管理员文章管理页面的视图名称
        return "admin-articles";
    }

    /**
     * 文章编辑页面处理方法
     * 根据文章ID获取文章信息用于编辑，或创建新的文章编辑页面
     * 包含权限检查，确保用户只能编辑自己的文章
     * 
     * @param id 文章的唯一标识ID，可选参数，如果为空则表示创建新文章
     * @param model 用于向视图传递数据的模型对象
     * @param session HTTP会话对象，用于获取当前登录用户信息
     * @return 返回文章编辑页面的视图名称
     */
    @GetMapping("/admin/article/edit")
    public String editPage(@RequestParam(value = "id", required = false) Long id, Model model, HttpSession session) {
        // 从会话中获取当前登录用户
        User user = (User) session.getAttribute("currentUser");
        // 声明文章变量
        Article article = null;
        // 获取所有分类信息，用于页面显示
        List<Category> categories = categoryService.listAll();
        
        if (id != null) {
            // 根据ID获取文章信息
            article = articleService.getById(id);
            // 检查权限：现在所有用户（包括管理员）只能编辑自己的文章
            if (article != null && user != null && user.getId() != null && (article.getAuthorId() == null || !article.getAuthorId().equals(user.getId()))) {
                // 不是文章作者，无权编辑
                model.addAttribute("message", "您无权编辑此文章，因为您不是该文章的作者");
                model.addAttribute("pageTitle", "错误");
                return "error";
            }
        }
        
        if (article == null) {
            // 如果文章不存在，则创建一个新的文章对象
            article = new Article();
            // 新文章默认为发布状态
            article.setStatus("PUBLISHED");
        }
        
        // 将文章信息添加到模型中
        model.addAttribute("article", article);
        // 将分类信息添加到模型中
        model.addAttribute("categories", categories);
        // 设置页面标题
        model.addAttribute("pageTitle", "文章编辑");
        // 返回文章编辑页面的视图名称
        return "article-edit";
    }

    /**
     * 保存文章处理方法
     * 处理文章的创建和更新操作，设置文章的作者、状态、创建和更新时间
     * 
     * @param article 要保存的文章对象，包含文章的所有信息
     * @param session HTTP会话对象，用于获取当前登录用户信息
     * @return 重定向到文章列表页面
     */
    @PostMapping("/admin/article/save")
    public String saveArticle(Article article, HttpSession session) {
        // 从会话中获取当前登录用户
        User user = (User) session.getAttribute("currentUser");
        if (user != null) {
            // 设置文章作者ID
            article.setAuthorId(user.getId());
        }
        
        // 设置文章状态为发布
        article.setStatus("PUBLISHED");
        
        // 设置创建时间和更新时间
        if (article.getId() == null) {
            // 如果是新文章，设置创建时间和更新时间为当前时间
            article.setCreateTime(new Date());
            article.setUpdateTime(new Date());
        } else {
            // 如果是更新文章，保持原始创建时间，只更新更新时间
            Article existingArticle = articleService.getById(article.getId());
            article.setCreateTime(existingArticle.getCreateTime());
            article.setUpdateTime(new Date());
        }
        
        // 调用服务层方法保存或更新文章
        articleService.saveOrUpdate(article);
        // 重定向到文章列表页面
        return "redirect:/admin/article/list";
    }
    


    @GetMapping("/admin/article/delete/{id}")
    public String delete(@PathVariable("id") Long id, HttpSession session, Model model) {
        User user = (User) session.getAttribute("currentUser");
        Article article = articleService.getById(id);
        
        // 检查文章是否存在
        if (article == null) {
            return "redirect:/admin/article/list";
        }
        
        // 检查权限：现在所有用户（包括管理员）只能删除自己的文章
        if (user != null && user.getId() != null && article.getAuthorId() != null && article.getAuthorId().equals(user.getId())) {
            articleService.deleteById(id);
        } else {
            // 不是文章作者，无权删除
            model.addAttribute("message", "您无权删除此文章，因为您不是该文章的作者");
            model.addAttribute("pageTitle", "错误");
            return "error";
        }
        return "redirect:/admin/article/list";
    }
    
    @GetMapping("/admin/article/toggle-hidden/{id}")
    public String toggleHidden(@PathVariable("id") Long id, HttpSession session, Model model) {
        User user = (User) session.getAttribute("currentUser");
        Article article = articleService.getById(id);
        
        // 检查文章是否存在
        if (article == null) {
            return "redirect:/admin/article/list";
        }
        
        // 检查权限：只有管理员可以隐藏/取消隐藏文章
        if (user != null && user.isAdmin()) {
            articleService.toggleHiddenStatus(id);
        } else {
            // 非管理员无权操作
            model.addAttribute("message", "您无权隐藏/取消隐藏此文章");
            model.addAttribute("pageTitle", "错误");
            return "error";
        }
        return "redirect:/admin/article/list";
    }
}