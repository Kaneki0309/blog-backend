package com.example.blog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.blog.entity.User;

public interface UserService extends IService<User> {
    Long register(User user);
    String login(String username, String password);
    void logout(String token);
}
