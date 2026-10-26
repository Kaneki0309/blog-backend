package com.example.blog.interceptor;

import com.example.blog.util.JwtUtil;
import com.example.blog.util.RedisUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtInterceptorTest {

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private RedisUtil redisUtil;

    @InjectMocks
    private JwtInterceptor jwtInterceptor;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    @Test
    @DisplayName("没有 Authorization 头 -> 401")
    void noAuthorizationHeader() throws Exception {
        boolean pass = jwtInterceptor.preHandle(request, response, new Object());

        assertThat(pass).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("缺少 token");
    }

    @Test
    @DisplayName("Authorization 不是 Bearer 开头 -> 401")
    void notBearerPrefix() throws Exception {
        request.addHeader("Authorization", "Basic abc123");

        boolean pass = jwtInterceptor.preHandle(request, response, new Object());

        assertThat(pass).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("缺少 token");
    }

    @Test
    @DisplayName("token 签名错/过期 -> 401")
    void invalidToken() throws Exception {
        request.addHeader("Authorization", "Bearer fake.token.value");
        when(jwtUtil.validateToken("fake.token.value")).thenReturn(false);

        boolean pass = jwtInterceptor.preHandle(request, response, new Object());

        assertThat(pass).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("token 无效或已过期");
    }

    @Test
    @DisplayName("token 合法但 Redis 里没有（已注销）-> 401")
    void tokenRevoked() throws Exception {
        request.addHeader("Authorization", "Bearer good.token.value");
        when(jwtUtil.validateToken("good.token.value")).thenReturn(true);
        when(jwtUtil.getUserId("good.token.value")).thenReturn(8L);
        when(redisUtil.get("token:8")).thenReturn(null);

        boolean pass = jwtInterceptor.preHandle(request, response, new Object());

        assertThat(pass).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("已注销");
    }

    @Test
    @DisplayName("token 合法且 Redis 一致 -> 放行，并把 userId 塞进 request")
    void passAndPutUserId() throws Exception {
        request.addHeader("Authorization", "Bearer good.token.value");
        when(jwtUtil.validateToken("good.token.value")).thenReturn(true);
        when(jwtUtil.getUserId("good.token.value")).thenReturn(8L);
        when(redisUtil.get("token:8")).thenReturn("good.token.value");

        boolean pass = jwtInterceptor.preHandle(request, response, new Object());

        assertThat(pass).isTrue();
        assertThat(request.getAttribute("userId")).isEqualTo(8L);
    }
}
