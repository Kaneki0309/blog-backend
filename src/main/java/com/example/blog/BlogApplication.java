package com.example.blog;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 项目唯一入口。@SpringBootApplication 等价于：
 *   @Configuration + @EnableAutoConfiguration + @ComponentScan
 * 运行此类 main 方法即可启动整个 Web 服务（内嵌 Tomcat，默认端口 8080）。
 */
@SpringBootApplication
@MapperScan("com.example.blog.mapper")   // 扫描 Mapper 接口，交给 MyBatis-Plus 管理
public class BlogApplication {

    public static void main(String[] args) {
        SpringApplication.run(BlogApplication.class, args);
    }
}
