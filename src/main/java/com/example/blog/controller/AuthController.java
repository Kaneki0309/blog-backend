package com.example.blog.controller;

import com.example.blog.common.Result;
import com.example.blog.entity.User;
import com.example.blog.exception.BizException;
import com.example.blog.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import com.example.blog.util.JwtUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.blog.util.RedisUtil;
import java.util.concurrent.TimeUnit;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;



@RestController
@RequestMapping("/auth")
@Tag(name = "认证", description = "用户注册 / 登录 / 注销（登录态存 Redis，可强制下线）")
public class AuthController {

    private final UserService userService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RedisUtil redisUtil;

    @Value("${jwt.expire-minutes}")
    private long expireMinutes;

    @Autowired
    public AuthController(UserService userService, BCryptPasswordEncoder passwordEncoder, JwtUtil jwtUtil, RedisUtil redisUtil) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.redisUtil = redisUtil;
    }



    // 注册：POST /auth/register
    @Operation(summary = "用户注册", description = "明文密码经 BCrypt 加密后入库")
    @PostMapping("/register")
    public Result<Long> register(@RequestBody User user) {
        // 1. 加密密码（明文 → 哈希）
        String encoded = passwordEncoder.encode(user.getPassword());
        user.setPassword(encoded);

        // 2. 存库（created_at 用当前时间）
        user.setCreatedAt(java.time.LocalDateTime.now());

        // 3. 保存
        userService.save(user);

        // 4. 返回新用户 id
        return Result.success(user.getId());
    }
    // 登录：POST /auth/login
    @Operation(summary = "用户登录", description = "校验账号密码，成功后返回 JWT 并写入 Redis 登录态")
    @PostMapping("/login")
    public Result<String> login(@RequestBody User user) {
        String username = user.getUsername();
        String password = user.getPassword();

        // 1. 按用户名查用户
        QueryWrapper<User> qw = new QueryWrapper<>();
        qw.eq("username", username);
        User dbUser = userService.getOne(qw);
        if (dbUser == null) {
            throw new BizException(401, "用户不存在");
        }

        // 2. 比对密码（明文 vs 库里 BCrypt 哈希）
        if (!passwordEncoder.matches(password, dbUser.getPassword())) {
            throw new BizException(401, "密码错误");
        }

        // 3. 生成 token 并写 Redis 登录态（key=token:{userId}，TTL 与 JWT 过期一致）
        String token = jwtUtil.generateToken(dbUser.getId(), dbUser.getUsername());
        redisUtil.set("token:" + dbUser.getId(), token, expireMinutes, TimeUnit.MINUTES);
        return Result.success(token);

    }
    // 注销：POST /auth/logout —— 删掉 Redis 里的 token，使当前 token 立即失效
    @Operation(summary = "注销登录", description = "删除 Redis 中的 token，使当前 token 立即失效（强制下线）")
    @PostMapping("/logout")
    public Result<?> logout(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            String token = auth.substring(7);
            Long userId = jwtUtil.getUserId(token);
            redisUtil.delete("token:" + userId);
        }
        return Result.success(null);
    }


}
