package com.example.blog.common;

/**
 * 统一响应体（使用 Java 17 record，无需 Lombok）。
 * 后端所有接口建议都返回 Result<T>，前端按 code/message/data 统一处理。
 *
 * 示例：
 *   Result.success(data)        -> {code:200, message:"success", data:...}
 *   Result.error(400, "参数错误") -> {code:400, message:"参数错误", data:null}
 */
public record Result<T>(Integer code, String message, T data) {

    public static <T> Result<T> success(T data) {
        return new Result<>(200, "success", data);
    }

    public static <T> Result<T> error(Integer code, String message) {
        return new Result<>(code, message, null);
    }
}
