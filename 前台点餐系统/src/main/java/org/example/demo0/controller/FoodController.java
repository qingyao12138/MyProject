package org.example.demo0.controller;

import org.example.demo0.entity.Food;
import org.example.demo0.entity.Order;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.List;

import org.example.demo0.service.FoodService;
import org.example.demo0.service.OrderService;

@Controller
public class FoodController {

    private static final Logger log = LoggerFactory.getLogger(FoodController.class);
    private static final String IMAGE_SAVE_PATH = "E:/images/";

    @Autowired
    private FoodService foodService;
    @Autowired
    private OrderService orderService;

    @GetMapping("/")
    public String showIndex() {
        return "redirect:/main";
    }

    @GetMapping("/main")
    public String showMainPage(Model model) {
        List<Food> foods = foodService.getAllFoods();
        List<String> categories = foodService.getAllCategories();
        model.addAttribute("foods", foods);
        model.addAttribute("categories", categories);
        return "main";
    }

    @GetMapping("/manage")
    public String showManagePage(Model model) {
        List<Food> foods = foodService.getAllFoods();
        model.addAttribute("foods", foods);
        return "manage";
    }

    @GetMapping("/order")
    public String showOrdersPage(Model model) {
        List<Order> orders = orderService.getAllOrders();
        model.addAttribute("orders", orders);
        return "order";
    }

    @PostMapping("/addFood")
    public String addFood(@RequestParam String category,
                          @RequestParam String name,
                          @RequestParam Double price,
                          @RequestParam("image") MultipartFile image) {
        Food food = new Food();
        food.setCategory(category);
        food.setName(name);
        food.setPrice(price);
        int id = foodService.addFood(food);
        food.setId(id);
        saveImage(image, food.getId());
        return "redirect:/main";
    }

    @PostMapping("/updateFood")
    public String updateFood(@RequestParam Integer id,
                             @RequestParam String category,
                             @RequestParam String name,
                             @RequestParam Double price,
                             @RequestParam("image") MultipartFile image) {
        Food food = new Food();
        food.setId(id);
        food.setCategory(category);
        food.setName(name);
        food.setPrice(price);
        foodService.updateFood(food);
        saveImage(image, food.getId());
        return "redirect:/main";
    }

    @GetMapping("/main/category")
    public String showMainPageByCategory(@RequestParam String category, Model model) {
        List<Food> foods = foodService.getFoodsByCategory(category);
        List<String> categories = foodService.getAllCategories();
        model.addAttribute("foods", foods);
        model.addAttribute("categories", categories);
        return "main";
    }

    @PostMapping("/deleteFood")
    public String deleteFood(@RequestParam Integer id) {
        foodService.deleteFood(id);
        return "redirect:/manage";
    }

    @GetMapping("/cart")
    public String showCartPage() {
        return "cart";
    }

    private void saveImage(MultipartFile image, int id) {
        if (!image.isEmpty()) {
            try {
                File directory = new File(IMAGE_SAVE_PATH);
                if (!directory.exists()) {
                    directory.mkdirs();
                }
                String filePath = IMAGE_SAVE_PATH + id + ".jpg";
                image.transferTo(new File(filePath));
            } catch (IOException e) {
                log.error("保存图片失败, id={}", id, e);
            }
        }
    }
}
