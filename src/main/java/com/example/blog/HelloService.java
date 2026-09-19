package com.example.blog;

import org.springframework.stereotype.Service;

/**
 * D3 演示：Spring IoC / DI 依赖注入
 *
 * 核心概念：
 *   @Service 告诉 Spring："这是一个业务组件，请你帮我管理它的生命周期"
 *   Controller 不再 new HelloService()，而是通过 @Autowired 让 Spring 注入进来
 *
 * 好处：
 *   1. 解耦 —— Controller 不关心 Service 怎么创建的
 *   2. 可测试 —— 测试时可以替换成 mock 实现
 *   3. 统一管理 —— Spring 控制对象什么时候创建、什么时候销毁
 */
@Service
public class HelloService {

    /**
     * 根据名字生成问候语
     */
    public String greet(String name) {
        if (name == null || name.isBlank()) {
            return "Hello, 匿名用户！";
        }
        // 这里可以加任何业务逻辑：查数据库、调外部API、做计算等
        return "Hello, " + name + "! 欢迎来到我的博客系统";
    }

    /**
     * 获取系统状态信息
     */
    public String getStatus() {
        return "博客后端运行正常 | Spring Boot 3 + JDK 17";
    }
}
