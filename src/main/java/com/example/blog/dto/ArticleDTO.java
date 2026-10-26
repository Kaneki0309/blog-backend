package com.example.blog.dto;

import com.example.blog.entity.Article;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ArticleDTO(
        @NotBlank(message = "标题不能为空")
        @Size(max = 200, message = "标题不能超过 200 个字符")
        String title,

        @NotBlank(message = "正文不能为空")
        String content,

        Long categoryId,

        List<Long> tagIds
) {

    public Article toEntity() {
        Article article = new Article();
        article.setTitle(title);
        article.setContent(content);
        article.setCategoryId(categoryId);
        article.setTagIds(tagIds);
        return article;
    }
}
