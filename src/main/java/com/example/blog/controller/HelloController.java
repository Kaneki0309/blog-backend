package com.example.blog.controller;

import com.example.blog.HelloService;
import com.example.blog.common.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import com.example.blog.dto.UserDTO;
import jakarta.validation.Valid;

/**
 * D3 演示：Controller 层只负责「收请求 + 调 Service + 返回结果」
 *
 * 关键变化：
 *   之前：Controller 自己写 "Hello, xxx" 的拼接逻辑
 *   现在：Controller 通过 @Autowired 注入 HelloService，调用 service.greet(name)
 *
 * @Autowired 的含义：
 *   "Spring，请把容器里那个 HelloService 对象塞给我"
 *   你不需要（也不应该）自己 new HelloService()
 */
@RestController
public class HelloController {

    /**
     * Spring 自动注入 HelloService 实例
     * 等价于：HelloService service = Spring容器.getBean(HelloService.class)
     */
    private final HelloService helloService;

    // 构造器注入（推荐方式，比字段注入更清晰）
    @Autowired
    public HelloController(HelloService helloService) {
        this.helloService = helloService;
    }

    /**
     * 访问示例：
     *   http://localhost:8080/hello?name=Tom
     *   http://localhost:8080/hello              （不传 name，默认 World）
     */
    @GetMapping("/hello")
    public Result<String> hello(@RequestParam(defaultValue = "World") String name) {
        // 逻辑委托给 Service 层 —— Controller 不写业务
        String message = helloService.greet(name);
        return Result.success(message);
    }

    /**
     * 额外接口：查看系统状态
     * 访问：http://localhost:8080/status
     */
    @GetMapping("/status")
    public Result<String> status() {
        return Result.success(helloService.getStatus());
    }
    // 1. POST + @RequestBody：接收请求体里的 JSON
    @PostMapping("/hello/post")
    public Result<String> helloPost(@Valid @RequestBody UserDTO userDTO) {
        return  Result.success("用户名："+userDTO.name()+"邮箱："+userDTO.email()+"年龄："+userDTO.age());

    }

    // 2. GET + @PathVariable：从 URL 路径里取参数
    @GetMapping("/hello/{id}")
    public Result<String> helloById(@PathVariable Long id) {
        // TODO: 返回 "你查询的 id 是 " + id
        return Result.success("你查询的 id 是：" + id);
    }

    // 3. GET + @RequestParam：对比查询参数
    @GetMapping("/hello/search")
    public Result<String> helloSearch(@RequestParam String keyword) {
        // TODO: 返回 "你搜索的关键词是 " + keyword
        return Result.success("你搜索的关键词是：" + keyword);
    }
    @GetMapping("/hello/echo")
    public Result<String> helloword(@RequestParam String word) {
        return Result.success("你输入的是："+word);
    }
}
