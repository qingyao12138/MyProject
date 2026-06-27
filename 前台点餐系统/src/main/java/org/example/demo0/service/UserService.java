package org.example.demo0.service;

import org.example.demo0.dao.UserDao;
import org.example.demo0.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    @Autowired
    private UserDao userDao;

    public User login(String id, String password) {
        User user = userDao.findById(id);
        if (user != null && user.getPassword().equals(password)) {
            return user;
        }
        return null;
    }
}
