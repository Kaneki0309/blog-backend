package com.example.blog.controller;

import com.example.blog.common.Result;
import com.example.blog.entity.Category;
import com.example.blog.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/categories")
@Tag(name = "分类管理", description = "文章分类的增删改查")
public class CategoryController {

    private final CategoryService categoryService;

    @Autowired
    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    // 新增分类：POST /categories
    @Operation(summary = "新增分类")
    @PostMapping
    public Result<Long> create(@RequestBody Category category) {
        categoryService.save(category);
        return Result.success(category.getId());
    }

    // 列表：GET /categories
    @Operation(summary = "分类列表")
    @GetMapping
    public Result<?> list() {
        return Result.success(categoryService.list());
    }

    // 详情：GET /categories/{id}
    @Operation(summary = "分类详情")
    @GetMapping("/{id}")
    public Result<Category> getById(@PathVariable Long id) {
        return Result.success(categoryService.getById(id));
    }

    // 修改：PUT /categories/{id}
    @Operation(summary = "修改分类")
    @PutMapping("/{id}")
    public Result<?> update(@PathVariable Long id, @RequestBody Category category) {
        category.setId(id);
        categoryService.updateById(category);
        return Result.success(category);
    }

    // 删除：DELETE /categories/{id}
    @Operation(summary = "删除分类")
    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        categoryService.removeById(id);
        return Result.success(null);
    }
}
