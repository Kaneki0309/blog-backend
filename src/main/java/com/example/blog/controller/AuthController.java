package com.example.blog.controller;

import com.example.blog.common.Result;
import com.example.blog.dto.LoginDTO;
import com.example.blog.dto.RegisterDTO;
import com.example.blog.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;


@RestController
@RequestMapping("/auth")
@Tag(name = "认证", description = "用户注册 / 登录 / 注销（登录态存 Redis，可强制下线）")
public class AuthController {

    private final UserService userService;

    @Autowired
    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "用户注册", description = "明文密码经 BCrypt 加密后入库")
    @PostMapping("/register")
    public Result<Long> register(@Valid @RequestBody RegisterDTO dto) {
        return Result.success(userService.register(dto.toEntity()));
    }

    @Operation(summary = "用户登录", description = "校验账号密码，成功后返回 JWT 并写入 Redis 登录态")
    @PostMapping("/login")
    public Result<String> login(@Valid @RequestBody LoginDTO dto) {
        return Result.success(userService.login(dto.username(), dto.password()));
    }

    @Operation(summary = "注销登录", description = "删除 Redis 中的 token，使当前 token 立即失效（强制下线）")
    @PostMapping("/logout")
    public Result<?> logout(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            userService.logout(auth.substring(7));
        }
        return Result.success(null);
    }
}
