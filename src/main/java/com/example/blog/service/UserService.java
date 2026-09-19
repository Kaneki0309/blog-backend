package com.example.blog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.blog.entity.Tag;
import com.example.blog.entity.User;

public interface UserService extends IService<User> {
    interface TagService extends IService<Tag> {
    }
}
