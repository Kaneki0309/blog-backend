package com.example.blog.exception;

/**
 * 业务异常：在 Service / Controller 层主动抛出，携带业务状态码 code 和提示信息 message。
 * 由 GlobalExceptionHandler 统一拦截，包装成 Result<T> 返回，避免每个接口自己 try-catch。
 *
 * 继承 RuntimeException，因此方法上无需声明 throws，异常会沿调用栈交给 @RestControllerAdvice。
 */
public class BizException extends RuntimeException {

    private final Integer code;

    public BizException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    /** 只传消息时默认 400（参数 / 业务校验失败） */
    public BizException(String message) {
        this(400, message);
    }

    public Integer getCode() {
        return code;
    }
}
