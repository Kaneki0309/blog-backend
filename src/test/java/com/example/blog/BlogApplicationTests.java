package com.example.blog;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 最基础的上下文加载测试：Spring 容器能正常启动即通过。
 * 后续写业务代码后，可在此基础上补充 Controller / Service 的单元测试。
 */
@SpringBootTest
class BlogApplicationTests {

    @Test
    void contextLoads() {
    }
}
