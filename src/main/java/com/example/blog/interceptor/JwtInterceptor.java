package com.example.blog.interceptor;

import com.example.blog.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;import com.example.blog.util.RedisUtil;


@Component
public class JwtInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtUtil jwtUtil;
    @Autowired
    private RedisUtil redisUtil;


    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1. 取请求头 Authorization: Bearer <token>
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            writeUnauthorized(response, "未登录：缺少 token");
            return false;
        }

        // 2. 去掉 "Bearer " 前缀，取真正的 token
        String token = auth.substring(7);

        // 3. 校验是否合法 / 过期
        if (!jwtUtil.validateToken(token)) {
            writeUnauthorized(response, "token 无效或已过期");
            return false;
        }

// 3.5 校验 Redis 里是否仍有该 token（注销 / 过期则失效，支持主动踢下线）
        Long userId = jwtUtil.getUserId(token);
        String stored = redisUtil.get("token:" + userId);
        if (stored == null || !stored.equals(token)) {
            writeUnauthorized(response, "token 已注销或失效");
            return false;
        }

// 4. 校验通过，把 userId 存进 request 供后续 Controller 用
        request.setAttribute("userId", userId);
        return true; // 放行
        
    }

    // 校验失败：返回 401 JSON
    private void writeUnauthorized(HttpServletResponse response, String msg) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"message\":\"" + msg + "\"}");
    }
}
