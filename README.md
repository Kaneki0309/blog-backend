# blog-backend

基于 **Spring Boot 3.3.4 + JDK 17** 的博客系统后端，作为后端实习面试的实战项目。

覆盖：用户鉴权（JWT + Redis）、文章 / 分类 / 标签的增删改查、Redis 缓存、统一响应与全局异常处理、接口文档（Knife4j）。

---

## 技术栈

| 分类 | 技术 |
|------|------|
| 核心框架 | Spring Boot 3.3.4 / JDK 17 |
| 持久层 | MyBatis-Plus 3.5.9 |
| 数据库 | MySQL 8.x |
| 缓存 | Redis（文章列表 / 详情缓存，token 存储） |
| 鉴权 | JWT（jjwt 0.12.6）+ BCrypt 密码加密 |
| 接口文档 | Knife4j 4.5.0（OpenAPI 3） |
| 统一返回 | `Result<T>` record |

---

## 环境要求

- JDK 17
- Maven 3.8+
- MySQL（本地，库名 `blog_db`）
- Redis（本地，默认 6379，无密码）

> 数据库账号密码、Redis 配置、JWT 密钥都在 `src/main/resources/application.yml` 中，按本机环境修改。

---

## 目录结构

```
blog-backend
├── pom.xml
├── src/main/java/com/example/blog
│   ├── BlogApplication.java          # 启动类
│   ├── common
│   │   └── Result.java                # 统一响应体 record(code, message, data)
│   ├── config
│   │   ├── Knife4jConfig.java         # 接口文档 OpenAPI 配置
│   │   ├── MyBatisPlusConfig.java     # 分页拦截器
│   │   ├── SecurityConfig.java        # 密码编码器（BCrypt）
│   │   └── WebConfig.java             # 拦截器 / 文档路径放行
│   ├── controller                     # 接口层：Article / Auth / Category / Tag / Hello
│   ├── service / impl                 # 业务层
│   ├── mapper                         # MyBatis-Plus Mapper
│   ├── entity                         # 数据库实体
│   ├── dto
│   │   └── UserDTO.java               # 登录/注册入参（含 @Valid 校验）
│   ├── exception
│   │   └── BizException.java          # 业务异常（code + message）
│   ├── handler
│   │   └── GlobalExceptionHandler.java# 全局异常处理器（@RestControllerAdvice）
│   ├── interceptor
│   │   └── JwtInterceptor.java        # JWT 校验 + Redis token 比对
│   └── util
│       ├── JwtUtil.java               # JWT 生成 / 解析
│       └── RedisUtil.java             # Redis 封装（含 LocalDateTime 序列化修复）
└── src/main/resources
    ├── application.yml                 # 主配置
    └── application-prod.yml            # 生产配置（关闭接口文档）
```

---

## 快速开始

1. **建库**：本地 MySQL 创建 `blog_db`（字符集 utf8mb4）。
2. **改配置**：按本机修改 `application.yml` 里的 `spring.datasource` / `spring.redis` / `jwt.secret`。
3. **起 Redis**：本地启动 Redis（默认 6379）。
4. **启动**：运行 `BlogApplication`，默认端口 `8080`。
5. **看接口文档**：浏览器打开 `http://localhost:8080/doc.html`。

---

## 功能模块

- **用户鉴权**：注册（BCrypt 加密）/ 登录（签发 JWT，token 写入 Redis，TTL = 过期时间）/ 登出（删 Redis 实现强制下线）。
- **文章**：增删改查，带分类与标签；列表与详情走 Redis 缓存（Cache-Aside），写操作失效缓存。
- **分类 / 标签**：基础 CRUD。
- **统一响应**：所有接口返回 `Result<T>`（`{code, message, data}`），前端按 `code` 统一处理。
- **全局异常处理**：`BizException` 在业务层抛出，由 `GlobalExceptionHandler` 统一包成 `Result`；HTTP 状态码与业务码保持一致（如 404 / 403 / 401）。

---

## 接口文档与部署安全

开发期打开 `http://localhost:8080/doc.html` 即可查看全部接口。

> ⚠️ **不要把 `/doc.html` 暴露到公网**。它默认只在 `localhost` 可访问；若部署到服务器，**仅 `knife4j.enable: false` 并不能真正关闭文档端点**（已实测：`/doc.html`、`/v3/api-docs` 仍可达）。`application-prod.yml` 通过多重手段彻底关闭：`springdoc.api-docs.enabled=false`（关接口 JSON）+ `spring.web.resources.add-mappings=false`（关文档静态页）+ 排除 `Knife4jAutoConfiguration`，让 `/doc.html`、`/v3/api-docs`、`/swagger-ui.html` **全部返回 404**（已实测验证）。面试演示推荐用「本机 + 屏幕共享」，或 Knife4j 的「离线文档」导出 HTML/Markdown 直接发给 reviewer，零暴露风险。

启动生产包：

```bash
java -jar blog-backend.jar --spring.profiles.active=prod
```
