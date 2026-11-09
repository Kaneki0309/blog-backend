package com.example.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.blog.entity.ArticleLike;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;




public interface ArticleLikeMapper extends BaseMapper<ArticleLike> {
    @Insert("INSERT IGNORE INTO t_article_like (article_id, user_id, created_at) " +
            "VALUES (#{articleId}, #{userId}, NOW())")
    int insertIgnore(@Param("articleId") Long articleId, @Param("userId") Long userId);
}
