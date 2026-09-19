package com.example.blog.controller;

import com.example.blog.common.Result;
import com.example.blog.entity.Tag;
import com.example.blog.service.TagService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/tags")
public class TagController {

    private final TagService tagService;

    @Autowired
    public TagController(TagService tagService) {
        this.tagService = tagService;
    }

    @Operation(summary = "新增标签")
    @PostMapping
    public Result<Long> create(@RequestBody Tag tag) {
        tagService.save(tag);
        return Result.success(tag.getId());
    }

    @Operation(summary = "标签列表")
    @GetMapping
    public Result<?> list() {
        return Result.success(tagService.list());
    }

    @Operation(summary = "标签详情")
    @GetMapping("/{id}")
    public Result<Tag> getById(@PathVariable Long id) {
        return Result.success(tagService.getById(id));
    }

    @Operation(summary = "修改标签")
    @PutMapping("/{id}")
    public Result<?> update(@PathVariable Long id, @RequestBody Tag tag) {
        tag.setId(id);
        tagService.updateById(tag);
        return Result.success(tag);
    }

    @Operation(summary = "删除标签")
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        tagService.removeById(id);
        return Result.success(null);
    }
}
