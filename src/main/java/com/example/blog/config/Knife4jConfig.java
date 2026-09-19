package com.example.blog.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class Knife4jConfig {
    @Bean
    public OpenAPI blogOpenAPI() {
        return new OpenAPI().info(
            new Info()
                .title("blog-backend 接口文档")
                .description("Spring Boot 博客系统后端 API（W1–W5）")
                .version("1.0.0")
        );
    }
}
