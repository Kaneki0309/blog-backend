package com.example.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.blog.entity.Article;
import com.example.blog.entity.ArticleLike;
import com.example.blog.entity.ArticleTag;
import com.example.blog.exception.BizException;
import com.example.blog.mapper.ArticleLikeMapper;
import com.example.blog.mapper.ArticleMapper;
import com.example.blog.mapper.ArticleTagMapper;
import com.example.blog.service.ArticleService;
import com.example.blog.util.RedisUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Service
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article> implements ArticleService {

    private static final Logger log = LoggerFactory.getLogger(ArticleServiceImpl.class);
    private static final Long NULL_MARK_ID = -1L;
    private final RedisUtil redisUtil;
    private final ArticleTagMapper articleTagMapper;
    private final ArticleLikeMapper articleLikeMapper;

    @Autowired
    public ArticleServiceImpl(RedisUtil redisUtil,
                              ArticleTagMapper articleTagMapper,
                              ArticleLikeMapper articleLikeMapper) {
        this.redisUtil = redisUtil;
        this.articleTagMapper = articleTagMapper;
        this.articleLikeMapper = articleLikeMapper;
    }
    private  void evictAfterCommit(Runnable task){
        Runnable safe = () -> {
            try {
                task.run();
                log.debug("缓存清理完成（事务已提交）");
            } catch (Exception e) {
                log.warn("缓存清理失败，等 TTL 过期兜底", e);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safe.run();
                }
            });
        } else {
            safe.run();
        }
    }

    @Override
    public Page<Article> listWithCache(Long categoryId, String keyword, long page, long size) {
        // ① 拼缓存 key
        String ver = "0";
        boolean redisOk = true;
        try {
            String v = redisUtil.get("article:list:ver");
            if (v != null) ver = v;
        } catch (Exception e) {
            redisOk = false;
            log.warn("Redis 不可用，本次跳过列表缓存", e);
        }

        String key = String.format("article:list:v%s:%s:%s:%d:%d", ver== null ? "0" : ver,
                categoryId == null ? "all" : categoryId,
                (keyword == null || keyword.isBlank()) ? "none" : keyword,
                page, size);

        if (redisOk) {
            try {
                Page<Article> cached = redisUtil.getObject(key, new TypeReference<Page<Article>>() {});
                if (cached != null) return cached;
            } catch (Exception e) {
                log.warn("读缓存失败，降级查库", e);
            }
        }
        // ③ 未命中：查 DB
        QueryWrapper<Article> qw = new QueryWrapper<>();
        if (categoryId != null) qw.eq("category_id", categoryId);
        if (keyword != null && !keyword.isBlank()) qw.like("title", keyword);
        qw.orderByDesc("created_at");
        Page<Article> pageResult = page(new Page<>(page, size), qw);

        // ④ 回写缓存，TTL 加随机偏移防止雪崩
        if (redisOk) {
            try {
                int ttl = 300 + ThreadLocalRandom.current().nextInt(60);
                redisUtil.setObject(key, pageResult, ttl, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("写缓存失败，不影响本次返回", e);
            }
        }
        return pageResult;
    }

    @Override
    public Article getDetailWithCache(Long id) {
        String key = "article:detail:" + id;

        Article cached = readCache(key);
        if (cached != null) {
            return checkNullMark(cached);
        }

        String lockKey = "lock:article:detail:" + id;
        String token = UUID.randomUUID().toString();
        boolean gotLock = false;
        try {
            gotLock = redisUtil.setIfAbsent(lockKey, token, 10, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("抢锁失败，降级查库", e);
        }

        if (gotLock) {
            try {
                Article again = readCache(key);
                if (again != null) {
                    return checkNullMark(again);
                }
                return loadAndCache(id, key);
            } finally {
                try {
                    if (token.equals(redisUtil.get(lockKey))) {
                        redisUtil.delete(lockKey);
                    }
                } catch (Exception e) {
                    log.warn("释放锁失败，等待自动过期", e);
                }
            }
        }

        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Article retry = readCache(key);
        return retry != null ? checkNullMark(retry) : loadAndCache(id, key);
    }

    private Article readCache(String key) {
        try {
            return redisUtil.getObject(key, Article.class);
        } catch (Exception e) {
            log.warn("读缓存失败，降级查库", e);
            return null;
        }
    }

    private Article checkNullMark(Article cached) {
        if (NULL_MARK_ID.equals(cached.getId())) {
            throw new BizException(404, "文章不存在");
        }
        return cached;
    }

    private Article loadAndCache(Long id, String key) {
        Article article = getById(id);
        if (article == null) {
            Article mark = new Article();
            mark.setId(NULL_MARK_ID);
            try {
                redisUtil.setObject(key, mark, 60, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("写入空值缓存失败", e);
            }
            throw new BizException(404, "文章不存在");
        }
        try {
            int ttl = 600 + ThreadLocalRandom.current().nextInt(120);
            redisUtil.setObject(key, article, ttl, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("写缓存失败，不影响本次返回", e);
        }
        return article;
    }

    @Override
    @Transactional
    public Long createArticle(Article article, Long userId) {
        article.setUserId(userId);
        article.setCreatedAt(LocalDateTime.now());

        // 1. 先存文章，MP 把自增 id 回填进 article.getId()
        save(article);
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
        evictAfterCommit(() -> redisUtil.increment("article:list:ver"));
        return articleId;
    }

    @Override
    @Transactional
    public Article updateArticle(Long id, Article article, Long userId) {
        Article existing = getById(id);
        if (existing == null) {
            throw new BizException(404, "文章不存在");
        }
        if (!existing.getUserId().equals(userId)) {
            throw new BizException(403, "只能修改自己的文章");
        }
        article.setId(id);
        article.setUserId(userId);                       // 防止客户端篡改归属
        updateById(article);

        List<Long> tagIds = article.getTagIds();
        if (tagIds != null) {
            articleTagMapper.delete(new QueryWrapper<ArticleTag>().eq("article_id", id));
            for (Long tagId : tagIds) {
                ArticleTag at = new ArticleTag();
                at.setArticleId(id);
                at.setTagId(tagId);
                articleTagMapper.insert(at);
            }
        }

        evictAfterCommit(() -> { redisUtil.increment("article:list:ver");     // 改后让列表缓存失效
            redisUtil.delete("article:detail:" + id);
        });  // 让该文章详情缓存失效

        Article updated = getById(id);
        updated.setTagIds(tagIds);
        return updated;
    }

    @Override
    @Transactional
    public void deleteArticle(Long id, Long userId) {
        Article existing = getById(id);
        if (existing == null) {
            throw new BizException(404, "文章不存在");
        }
        if (!existing.getUserId().equals(userId)) {
            throw new BizException(403, "只能删除自己的文章");
        }
        removeById(id);
        articleTagMapper.delete(new QueryWrapper<ArticleTag>().eq("article_id", id));
        evictAfterCommit(() -> {
            redisUtil.increment("article:list:ver");
            redisUtil.delete("article:detail:" + id);
        });
    }
    @Override
    @Transactional
    public void like(Long articleId, Long userId) {
        boolean exists = getBaseMapper().exists(new LambdaQueryWrapper<Article>()
                .eq(Article::getId, articleId));
        if (!exists) {
            throw new BizException(404, "文章不存在");
        }

        if (articleLikeMapper.insertIgnore(articleId, userId) == 0) {
            return;
        }

        update(new LambdaUpdateWrapper<Article>()
                .eq(Article::getId, articleId)
                .setSql("like_count = like_count + 1"));

        evictAfterCommit(() -> {
            redisUtil.delete("article:detail:" + articleId);
            redisUtil.increment("article:list:ver");
        });
    }

    @Override
    @Transactional
    public void unlike(Long articleId, Long userId) {
        int rows = articleLikeMapper.delete(new LambdaQueryWrapper<ArticleLike>()
                .eq(ArticleLike::getArticleId, articleId)
                .eq(ArticleLike::getUserId, userId));

        if (rows == 0) {
            return;
        }

        update(new LambdaUpdateWrapper<Article>()
                .eq(Article::getId, articleId)
                .gt(Article::getLikeCount, 0)
                .setSql("like_count = like_count - 1"));

        evictAfterCommit(() -> {
            redisUtil.delete("article:detail:" + articleId);
            redisUtil.increment("article:list:ver");
        });
    }

    @Override
    public boolean isLiked(Long articleId, Long userId) {
        return articleLikeMapper.exists(new LambdaQueryWrapper<ArticleLike>()
                .eq(ArticleLike::getArticleId, articleId)
                .eq(ArticleLike::getUserId, userId));
    }

}
