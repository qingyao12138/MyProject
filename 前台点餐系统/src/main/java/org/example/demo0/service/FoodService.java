package org.example.demo0.service;

import org.example.demo0.entity.Food;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

import org.example.demo0.dao.FoodDao;

@Service
public class FoodService {

    @Autowired
    private FoodDao foodDao;

    public List<Food> getAllFoods() {
        return foodDao.findAll();
    }

    public List<Food> getFoodsByCategory(String category) {
        return foodDao.findByCategory(category);
    }

    public List<String> getAllCategories() {
        List<Food> foods = foodDao.findAll();
        return foods.stream().map(Food::getCategory).distinct().collect(Collectors.toList());
    }

    public int addFood(Food food) {
        return foodDao.addFood(food);
    }

    public void updateFood(Food food) {
        foodDao.updateFood(food);
    }

    public void deleteFood(Integer id) {
        foodDao.deleteFood(id);
    }
}
