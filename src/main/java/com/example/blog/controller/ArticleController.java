package com.example.blog.controller;

import com.example.blog.common.Result;
import com.example.blog.dto.ArticleDTO;
import com.example.blog.service.ArticleService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;


@RestController
@RequestMapping("/articles")
@Tag(name = "文章管理", description = "文章增删改查，列表/详情带 Redis 缓存（Cache-Aside）")
public class ArticleController {

    private final ArticleService articleService;

    @Autowired
    public ArticleController(ArticleService articleService) {
        this.articleService = articleService;
    }

    // 查文章列表（支持分类筛选 + 关键词搜索 + 分页）：GET /articles?categoryId=&keyword=&page=&size=
    @Operation(summary = "文章分页列表", description = "支持分类筛选 + 关键词搜索 + 分页，命中 Redis 缓存直接返回")
    @GetMapping
    public Result<?> list(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return Result.success(articleService.listWithCache(categoryId, keyword, page, size));
    }

    // 查单个：GET /articles/{id}
    @Operation(summary = "文章详情", description = "按 id 查单篇，命中 Redis 详情缓存直接返回")
    @GetMapping("/{id}")
    public Result<?> getOne(@PathVariable Long id) {
        return Result.success(articleService.getDetailWithCache(id));
    }

    @Operation(summary = "发布文章", description = "创建文章并写入标签中间表（事务），发布后列表缓存失效")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody ArticleDTO dto, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        return Result.success(articleService.createArticle(dto.toEntity(), userId));
    }

    @Operation(summary = "修改文章", description = "仅作者可改；改后列表 + 该详情缓存失效")
    @PutMapping("/{id}")
    public Result<?> update(@PathVariable Long id, @Valid @RequestBody ArticleDTO dto, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        return Result.success(articleService.updateArticle(id, dto.toEntity(), userId));
    }

    @Operation(summary = "删除文章", description = "仅作者可删；删后列表 + 该详情缓存失效")
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        articleService.deleteArticle(id, userId);
        return Result.success(null);
    }

    @Operation(summary = "点赞", description = "幂等：重复点赞返回成功但不重复计数")
    @PostMapping("/{id}/like")
    public Result<?> like(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        articleService.like(id, userId);
        return Result.success(null);
    }

    @Operation(summary = "取消点赞", description = "幂等：没点过也返回成功，计数不会变负")
    @DeleteMapping("/{id}/like")
    public Result<?> unlike(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        articleService.unlike(id, userId);
        return Result.success(null);
    }

    @Operation(summary = "是否已点赞", description = "返回当前登录用户对该文章的点赞状态，不走缓存")
    @GetMapping("/{id}/like")
    public Result<Boolean> isLiked(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        return Result.success(articleService.isLiked(id, userId));
    }

}
