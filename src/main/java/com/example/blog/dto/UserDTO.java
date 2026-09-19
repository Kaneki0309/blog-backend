package com.example.blog.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * W2 D1：请求参数 DTO（Data Transfer Object）
 *
 * 作用：专门用来「接收前端 POST 发来的 JSON 参数」的一个类。
 * 相比之前用 Map<String,String>，DTO 的好处：
 *   1. 字段名、类型一目了然，IDE 能自动提示
 *   2. 校验规则（@NotBlank / @Email）直接贴在字段上，集中管理
 *   3. 以后加参数只改这里，Controller 不动
 *
 * 校验注解说明：
 *   @NotBlank  → 字符串不能是 null、不能是 ""、不能是全空格
 *   @Email     → 必须符合邮箱格式
 *   message    → 校验不通过时给前端的提示文案
 */
public record UserDTO(
        @NotBlank(message = "用户名不能为空")
        String name,

        @Email(message = "邮箱格式不正确")
        String email,
        @Min (value=18,message="年龄不能小于18")
        @Max (value=100,message="年龄不能大于100")
        Integer age

) {

}
