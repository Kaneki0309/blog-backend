package com.example.blog;

import com.example.blog.service.ArticleService;
import com.example.blog.util.JwtUtil;
import com.example.blog.util.RedisUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BlogApplicationSmokeTest {

    private static final long PROBE_USER_ID = 999999L;
    private static final long ABSENT_ARTICLE_ID = 999999L;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private RedisUtil redisUtil;

    @AfterEach
    void cleanUp() {
        redisUtil.delete("token:" + PROBE_USER_ID);
        redisUtil.delete("article:detail:" + ABSENT_ARTICLE_ID);
    }

    @Test
    @DisplayName("冒烟 ①：关键 Bean 装配成功")
    void keyBeansPresent() {
        assertThat(context.getBean(ArticleService.class)).isNotNull();
        assertThat(context.getBean(JwtUtil.class)).isNotNull();
        assertThat(context.getBean(RedisUtil.class)).isNotNull();
    }

    @Test
    @DisplayName("冒烟 ②：接口文档端点可用")
    void apiDocsAvailable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists());
    }

    @Test
    @DisplayName("冒烟 ③：不带 token 访问受保护接口 -> 401")
    void protectedPathRejectsAnonymous() throws Exception {
        mockMvc.perform(get("/articles"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("冒烟 ④：真 token + Redis 登录态 -> 穿过拦截器打到数据库")
    void authenticatedRequestReachesDatabase() throws Exception {
        String token = jwtUtil.generateToken(PROBE_USER_ID, "smoke");
        redisUtil.set("token:" + PROBE_USER_ID, token, 5, TimeUnit.MINUTES);

        mockMvc.perform(get("/articles/" + ABSENT_ARTICLE_ID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }
}
