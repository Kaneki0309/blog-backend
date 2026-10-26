package com.example.blog.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.example.blog.entity.Article;

public interface ArticleService extends IService<Article> {
    Page<Article> listWithCache(Long categoryId, String keyword, long page, long size);
    Article getDetailWithCache(Long id);
    Long createArticle(Article article, Long userId);
    Article updateArticle(Long id, Article article, Long userId);
    void deleteArticle(Long id, Long userId);
}
