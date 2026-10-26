package com.example.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.blog.entity.User;
import com.example.blog.exception.BizException;
import com.example.blog.mapper.UserMapper;
import com.example.blog.service.UserService;
import com.example.blog.util.JwtUtil;
import com.example.blog.util.RedisUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RedisUtil redisUtil;

    @Value("${jwt.expire-minutes}")
    private long expireMinutes;

    @Autowired
    public UserServiceImpl(BCryptPasswordEncoder passwordEncoder, JwtUtil jwtUtil, RedisUtil redisUtil) {
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.redisUtil = redisUtil;
    }

    @Override
    public Long register(User user) {
        // 1. 加密密码（明文 → 哈希）
        String encoded = passwordEncoder.encode(user.getPassword());
        user.setPassword(encoded);

        // 2. 存库（created_at 用当前时间）
        user.setCreatedAt(LocalDateTime.now());

        // 3. 保存
        save(user);

        // 4. 返回新用户 id
        return user.getId();
    }

    @Override
    public String login(String username, String password) {
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("username", username);
        User dbUser = getOne(queryWrapper);
        if (dbUser == null) {
            throw new BizException(401, "用户不存在");
        }
        if (!passwordEncoder.matches(password, dbUser.getPassword())) {
            throw new BizException(401, "密码错误");
        }
        String token = jwtUtil.generateToken(dbUser.getId(), dbUser.getUsername());
        redisUtil.set("token:" + dbUser.getId(), token, expireMinutes, TimeUnit.MINUTES);
        return token;
    }

    @Override
    public void logout(String token) {
        Long id = jwtUtil.getUserId(token);
        redisUtil.delete("token:" + id);
    }
}
