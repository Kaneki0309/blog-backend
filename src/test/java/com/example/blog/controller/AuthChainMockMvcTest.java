package com.example.blog.controller;

import com.example.blog.entity.Article;
import com.example.blog.exception.BizException;
import com.example.blog.handler.GlobalExceptionHandler;
import com.example.blog.interceptor.JwtInterceptor;
import com.example.blog.service.ArticleService;
import com.example.blog.service.UserService;
import com.example.blog.util.JwtUtil;
import com.example.blog.util.RedisUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthChainMockMvcTest {

    private static final String SECRET = "blog-backend-test-secret-key-please-ignore-me-0123456789";

    @Mock
    private RedisUtil redisUtil;

    @Mock
    private ArticleService articleService;

    @Mock
    private UserService userService;

    private JwtUtil jwtUtil;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        ReflectionTestUtils.setField(jwtUtil, "expireMinutes", 60L);

        JwtInterceptor interceptor = new JwtInterceptor();
        ReflectionTestUtils.setField(interceptor, "jwtUtil", jwtUtil);
        ReflectionTestUtils.setField(interceptor, "redisUtil", redisUtil);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new ArticleController(articleService),
                        new AuthController(userService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .addMappedInterceptors(new String[]{"/articles/**", "/articles"}, interceptor)
                .build();
    }

    @Test
    @DisplayName("① 不带头访问受保护接口 -> 401")
    void noHeader() throws Exception {
        mockMvc.perform(get("/articles/8"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("未登录：缺少 token"));
    }

    @Test
    @DisplayName("② 伪造 token -> 401")
    void fakeToken() throws Exception {
        mockMvc.perform(get("/articles/8").header("Authorization", "Bearer fake.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("token 无效或已过期"));
    }

    @Test
    @DisplayName("③ token 合法但 Redis 无登录态（已注销）-> 401")
    void revokedToken() throws Exception {
        String token = jwtUtil.generateToken(8L, "alice");
        when(redisUtil.get("token:8")).thenReturn(null);

        mockMvc.perform(get("/articles/8").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("token 已注销或失效"));
    }

    @Test
    @DisplayName("④ token 合法且登录态在 -> 200，请求真正打到 Controller")
    void validTokenPasses() throws Exception {
        String token = jwtUtil.generateToken(8L, "alice");
        when(redisUtil.get("token:8")).thenReturn(token);

        Article article = new Article();
        article.setId(8L);
        article.setTitle("缓存加固笔记");
        when(articleService.getDetailWithCache(8L)).thenReturn(article);

        mockMvc.perform(get("/articles/8").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.title").value("缓存加固笔记"));
    }

    @Test
    @DisplayName("⑤ 拦截器解出的 userId 传给 Service，body 里塞的 userId 无效")
    void userIdFromTokenNotBody() throws Exception {
        String token = jwtUtil.generateToken(8L, "alice");
        when(redisUtil.get("token:8")).thenReturn(token);
        when(articleService.createArticle(any(Article.class), eq(8L))).thenReturn(100L);

        mockMvc.perform(post("/articles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"T\",\"content\":\"C\",\"userId\":999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(100));

        ArgumentCaptor<Article> captor = ArgumentCaptor.forClass(Article.class);
        verify(articleService).createArticle(captor.capture(), eq(8L));
        assertThat(captor.getValue().getUserId()).isNull();
    }

    @Test
    @DisplayName("⑥ DTO 校验失败 -> code 400，被全局异常处理器接住")
    void validationFailed() throws Exception {
        String token = jwtUtil.generateToken(8L, "alice");
        when(redisUtil.get("token:8")).thenReturn(token);

        mockMvc.perform(post("/articles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"content\":\"C\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数校验失败：标题不能为空"));
    }

    @Test
    @DisplayName("⑦ /auth/** 不在拦截范围：不带头也能进 Controller")
    void authPathExcluded() throws Exception {
        when(userService.login("alice", "123456")).thenReturn("mocked.jwt.token");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("mocked.jwt.token"));
    }

    @Test
    @DisplayName("⑧ 业务异常 -> HTTP 状态码与 code 对齐（401）")
    void bizExceptionMapping() throws Exception {
        when(userService.login("bob", "123456")).thenThrow(new BizException(401, "用户不存在"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"123456\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("用户不存在"));
    }
}
