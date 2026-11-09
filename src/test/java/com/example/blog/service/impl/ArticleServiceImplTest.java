package com.example.blog.service.impl;

import com.example.blog.entity.Article;
import com.example.blog.entity.ArticleTag;
import com.example.blog.exception.BizException;
import com.example.blog.mapper.ArticleLikeMapper;
import com.example.blog.mapper.ArticleMapper;
import com.example.blog.mapper.ArticleTagMapper;
import com.example.blog.util.RedisUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArticleServiceImplTest {

    @Mock
    private RedisUtil redisUtil;

    @Mock
    private ArticleMapper articleMapper;

    @Mock
    private ArticleTagMapper articleTagMapper;

    @Mock
    private ArticleLikeMapper articleLikeMapper;

    @InjectMocks
    private ArticleServiceImpl articleService;

    @BeforeEach
    void injectBaseMapper() {
        ReflectionTestUtils.setField(articleService, "baseMapper", articleMapper);
    }

    @Test
    @DisplayName("详情：缓存命中 -> 直接返回，一次库都不查")
    void detailCacheHit() throws Exception {
        Article cached = new Article();
        cached.setId(8L);
        cached.setTitle("缓存加固笔记");
        when(redisUtil.getObject("article:detail:8", Article.class)).thenReturn(cached);

        Article result = articleService.getDetailWithCache(8L);

        assertThat(result.getTitle()).isEqualTo("缓存加固笔记");
        verify(articleMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("详情：缓存未命中 -> 查库并回写缓存，TTL 在 600~719 秒")
    void detailCacheMissThenLoad() throws Exception {
        Article dbArticle = new Article();
        dbArticle.setId(8L);
        dbArticle.setTitle("来自数据库");
        when(redisUtil.getObject("article:detail:8", Article.class)).thenReturn(null);
        when(redisUtil.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(articleMapper.selectById(8L)).thenReturn(dbArticle);

        Article result = articleService.getDetailWithCache(8L);

        assertThat(result.getTitle()).isEqualTo("来自数据库");

        ArgumentCaptor<Long> ttl = ArgumentCaptor.forClass(Long.class);
        verify(redisUtil).setObject(eq("article:detail:8"), eq(dbArticle), ttl.capture(), eq(TimeUnit.SECONDS));
        assertThat(ttl.getValue()).isBetween(600L, 719L);
    }

    @Test
    @DisplayName("详情：命中空值哨兵 -> 404 且不查库")
    void detailNullMarkThrows404() throws Exception {
        Article mark = new Article();
        mark.setId(-1L);
        when(redisUtil.getObject("article:detail:8", Article.class)).thenReturn(mark);

        assertThatThrownBy(() -> articleService.getDetailWithCache(8L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(404));
        verify(articleMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("详情：库里也没有 -> 写哨兵 60 秒 + 404")
    void detailNotFoundWritesSentinel() throws Exception {
        when(redisUtil.getObject("article:detail:8", Article.class)).thenReturn(null);
        when(redisUtil.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(articleMapper.selectById(8L)).thenReturn(null);

        assertThatThrownBy(() -> articleService.getDetailWithCache(8L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(404));

        ArgumentCaptor<Article> mark = ArgumentCaptor.forClass(Article.class);
        verify(redisUtil).setObject(eq("article:detail:8"), mark.capture(), eq(60L), eq(TimeUnit.SECONDS));
        assertThat(mark.getValue().getId()).isEqualTo(-1L);
    }

    @Test
    @DisplayName("详情：抢锁失败 -> 降级返回缓存，不查库")
    void detailLockBusyFallsBack() throws Exception {
        Article cached = new Article();
        cached.setId(8L);
        cached.setTitle("兜底数据");
        when(redisUtil.getObject("article:detail:8", Article.class)).thenReturn(null, cached);
        when(redisUtil.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(false);

        Article result = articleService.getDetailWithCache(8L);

        assertThat(result.getTitle()).isEqualTo("兜底数据");
        verify(articleMapper, never()).selectById(any());
    }

    @Test
    @DisplayName("新增：标签写入中间表")
    void createArticleInsertsArticleTags() throws Exception {
        when(articleMapper.insert(any(Article.class))).thenAnswer(inv -> {
            Article saved = inv.getArgument(0);
            saved.setId(100L);
            return 1;
        });

        Article input = new Article();
        input.setTitle("新文章");
        input.setContent("正文");
        input.setTagIds(List.of(1L, 2L));

        Long id = articleService.createArticle(input, 8L);

        assertThat(id).isEqualTo(100L);

        ArgumentCaptor<ArticleTag> tags = ArgumentCaptor.forClass(ArticleTag.class);
        verify(articleTagMapper, times(2)).insert(tags.capture());
        assertThat(tags.getAllValues())
                .extracting(ArticleTag::getArticleId, ArticleTag::getTagId)
                .containsExactly(tuple(100L, 1L), tuple(100L, 2L));
        verify(redisUtil).increment("article:list:ver");
    }

    @Test
    @DisplayName("修改：文章不存在 -> 404")
    void updateArticleNotFound() {
        when(articleMapper.selectById(8L)).thenReturn(null);

        assertThatThrownBy(() -> articleService.updateArticle(8L, new Article(), 8L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(404));
    }

    @Test
    @DisplayName("修改：不是作者 -> 403")
    void updateArticleNotOwner() {
        Article existing = new Article();
        existing.setId(8L);
        existing.setUserId(99L);
        when(articleMapper.selectById(8L)).thenReturn(existing);

        assertThatThrownBy(() -> articleService.updateArticle(8L, new Article(), 8L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(403));
    }

    @Test
    @DisplayName("修改成功：标签先删后插 + 列表版本号 +1 + 详情缓存失效")
    void updateArticleEvictsCacheAndSyncTags() {
        Article existing = new Article();
        existing.setId(8L);
        existing.setUserId(8L);

        Article reloaded = new Article();
        reloaded.setId(8L);
        reloaded.setUserId(8L);
        reloaded.setTitle("改后的标题");

        when(articleMapper.selectById(8L)).thenReturn(existing, reloaded);

        Article input = new Article();
        input.setTitle("改后的标题");
        input.setTagIds(List.of(1L, 2L));

        Article result = articleService.updateArticle(8L, input, 8L);

        assertThat(result.getTitle()).isEqualTo("改后的标题");
        verify(articleTagMapper, times(1)).delete(any());
        verify(articleTagMapper, times(2)).insert(any(ArticleTag.class));
        verify(redisUtil).increment("article:list:ver");
        verify(redisUtil).delete("article:detail:8");
    }

    @Test
    @DisplayName("点赞：文章不存在 -> 404 且不写明细")
    void likeArticleNotFound() {
        when(articleMapper.exists(any())).thenReturn(false);

        assertThatThrownBy(() -> articleService.like(999999L, 1L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(404));

        verify(articleLikeMapper, never()).insertIgnore(anyLong(), anyLong());
        verify(articleMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("点赞：首次 -> 写明细 + 计数 +1 + 缓存失效")
    void likeFirstTimeIncrementsCount() {
        when(articleMapper.exists(any())).thenReturn(true);
        when(articleLikeMapper.insertIgnore(8L, 1L)).thenReturn(1);

        articleService.like(8L, 1L);

        verify(articleMapper).update(isNull(), any());
        verify(redisUtil).delete("article:detail:8");
        verify(redisUtil).increment("article:list:ver");
    }

    @Test
    @DisplayName("点赞：重复点赞 -> 不加计数、不动缓存")
    void likeDuplicateIsIdempotent() {
        when(articleMapper.exists(any())).thenReturn(true);
        when(articleLikeMapper.insertIgnore(8L, 1L)).thenReturn(0);

        articleService.like(8L, 1L);

        verify(articleMapper, never()).update(any(), any());
        verify(redisUtil, never()).delete(anyString());
        verify(redisUtil, never()).increment(anyString());
    }

    @Test
    @DisplayName("取消点赞：点过 -> 删明细 + 计数 -1 + 缓存失效")
    void unlikeFirstTimeDecrementsCount() {
        when(articleLikeMapper.delete(any())).thenReturn(1);

        articleService.unlike(8L, 1L);

        verify(articleMapper).update(isNull(), any());
        verify(redisUtil).delete("article:detail:8");
        verify(redisUtil).increment("article:list:ver");
    }

    @Test
    @DisplayName("取消点赞：没点过 -> 不减计数、不动缓存")
    void unlikeNotLikedIsIdempotent() {
        when(articleLikeMapper.delete(any())).thenReturn(0);

        articleService.unlike(8L, 1L);

        verify(articleMapper, never()).update(any(), any());
        verify(redisUtil, never()).delete(anyString());
        verify(redisUtil, never()).increment(anyString());
    }
}
