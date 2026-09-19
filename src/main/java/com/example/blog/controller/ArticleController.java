package com.example.blog.controller;

import com.example.blog.common.Result;
import com.example.blog.entity.Article;
import com.example.blog.exception.BizException;
import com.example.blog.service.ArticleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.blog.entity.ArticleTag;
import com.example.blog.mapper.ArticleTagMapper;
import org.springframework.transaction.annotation.Transactional;
import com.example.blog.util.RedisUtil;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.core.type.TypeReference;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;


@RestController
@RequestMapping("/articles")
@Tag(name = "文章管理", description = "文章增删改查，列表/详情带 Redis 缓存（Cache-Aside）")
public class ArticleController {

    private final ArticleService articleService;
    private final ArticleTagMapper articleTagMapper;
    private final RedisUtil redisUtil;

    @Autowired
    public ArticleController(ArticleService articleService, ArticleTagMapper articleTagMapper, RedisUtil redisUtil) {
        this.articleService = articleService;
        this.articleTagMapper = articleTagMapper;
        this.redisUtil = redisUtil;
    }

    // 查文章列表（支持分类筛选 + 关键词搜索 + 分页）：GET /articles?categoryId=&keyword=&page=&size=
    @Operation(summary = "文章分页列表", description = "支持分类筛选 + 关键词搜索 + 分页，命中 Redis 缓存直接返回")
    @GetMapping
    public Result<?> list(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {

        // ① 拼缓存 key
        String key = String.format("article:list:%s:%s:%d:%d",
                categoryId == null ? "all" : categoryId,
                (keyword == null || keyword.isBlank()) ? "none" : keyword,
                page, size);

        // ② 先查缓存，命中直接返回（跳过 DB）
        try {
            Page<Article> cached = redisUtil.getObject(key, new TypeReference<Page<Article>>() {});
            if (cached != null) {
                return Result.success(cached);
            }
        } catch (Exception e) {
            // 缓存读异常不阻塞主流程，降级查 DB
        }

        // ③ 未命中：查 DB
        QueryWrapper<Article> qw = new QueryWrapper<>();
        if (categoryId != null) qw.eq("category_id", categoryId);
        if (keyword != null && !keyword.isBlank()) qw.like("title", keyword);
        qw.orderByDesc("created_at");
        Page<Article> pageResult = articleService.page(new Page<>(page, size), qw);

        // ④ 回写缓存，带 5 分钟 TTL
        try {
            redisUtil.setObject(key, pageResult, 5, TimeUnit.MINUTES);
        } catch (Exception e) {
            // 写缓存失败不影响返回
        }
        return Result.success(pageResult);
    }


    // 查单个：GET /articles/{id}
    // 查单个：GET /articles/{id}
    @Operation(summary = "文章详情", description = "按 id 查单篇，命中 Redis 详情缓存直接返回")
    @GetMapping("/{id}")
    public Result<?> getOne(@PathVariable Long id) {
        String key = "article:detail:" + id;
        // ① 先查缓存，命中直接返回
        try {
            Article cached = redisUtil.getObject(key, Article.class);   // 单对象用 Class 重载，不用 TypeReference
            if (cached != null) {
                return Result.success(cached);
            }
        } catch (Exception e) {
            // 缓存异常降级查 DB
        }
        // ② 未命中查 DB
        Article article = articleService.getById(id);
        if (article == null) {
            throw new BizException(404, "文章不存在");
        }
        // ③ 回写缓存，10 分钟 TTL
        try {
            redisUtil.setObject(key, article, 10, TimeUnit.MINUTES);
        } catch (Exception e) {
            // 写缓存失败不影响返回
        }
        return Result.success(article);
    }


    @Operation(summary = "发布文章", description = "创建文章并写入标签中间表（事务），发布后列表缓存失效")
    @PostMapping
    @Transactional   // 文章 + 标签关联要么都成功，要么都回滚
    public Result<Long> create(@RequestBody Article article, HttpServletRequest request) {
        // 作者归属（从拦截器取真实 userId，不信客户端传的）
        Long userId = (Long) request.getAttribute("userId");
        article.setUserId(userId);
        article.setCreatedAt(java.time.LocalDateTime.now());

        // 1. 先存文章，MP 把自增 id 回填进 article.getId()
        articleService.save(article);
        Long articleId = article.getId();

        // 2. 再逐条写入中间表 t_article_tag，建立多对多关联
        List<Long> tagIds = article.getTagIds();
        if (tagIds != null) {
            for (Long tagId : tagIds) {
                ArticleTag at = new ArticleTag();
                at.setArticleId(articleId);
                at.setTagId(tagId);
                articleTagMapper.insert(at);
            }
        }
        redisUtil.deleteByPattern("article:list:*");   // 写后让列表缓存失效，下次读回源重建
        return Result.success(articleId);
    }
    @Operation(summary = "修改文章", description = "仅作者可改；改后列表 + 该详情缓存失效")
    @PutMapping("/{id}")
    public Result<?> update(@PathVariable Long id, @RequestBody Article article, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        Article existing = articleService.getById(id);
        if (existing == null)throw new BizException(404, "文章不存在");
        if (!existing.getUserId().equals(userId)) throw new BizException(403, "只能修改自己的文章");
        article.setId(id);
        article.setUserId(userId);                       // 防止客户端篡改归属
        articleService.updateById(article);
        redisUtil.deleteByPattern("article:list:*");
        redisUtil.deleteByPattern("article:detail:" + id);   // 让该文章详情缓存失效
        // 改后让列表缓存失效
        return Result.success(article);
    }
    @Operation(summary = "删除文章", description = "仅作者可删；删后列表 + 该详情缓存失效")
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        Article existing = articleService.getById(id);
        if (existing == null) throw new BizException(404, "文章不存在");
        if (!existing.getUserId().equals(userId)) throw new BizException(403, "只能删除自己的文章");
        articleService.removeById(id);
        redisUtil.deleteByPattern("article:list:*");   // 删后让列表缓存失效
        redisUtil.deleteByPattern("article:detail:" + id);   // 让该文章详情缓存失效
        return Result.success(null);
    }

}
