package com.example.blog.handler;

import com.example.blog.common.Result;
import com.example.blog.exception.BizException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 *
 * 问题：接口一旦报错，Spring 默认返回 HTTP 500 + 一整页异常堆栈，前端很难处理。
 * 解决：用 @RestControllerAdvice 统一拦截所有 Controller 抛出的异常，
 *      全部包成 Result<T> 返回，和正常接口长得一模一样。
 *
 * @RestControllerAdvice = @ControllerAdvice + @ResponseBody
 *   → 这里方法返回的 Result 会直接被序列化成 JSON（不需要每个接口自己 try-catch）
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 1. 参数类型不匹配：如 /hello/abc 里 id 应该是数字，却传了字母
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return Result.error(400, "参数类型错误：" + ex.getName() + " 格式不正确");
    }

    // 2. 缺少必填参数：如 /hello/search 没传 keyword
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException ex) {
        return Result.error(400, "缺少必填参数：" + ex.getParameterName());
    }

    // 3. 请求体 JSON 格式错误：POST 发了非法 JSON（或空 body）
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleBodyNotReadable(HttpMessageNotReadableException ex) {
        return Result.error(400, "请求体格式错误，请检查 JSON");
    }

    // 3.5 参数校验失败：DTO 上 @NotBlank/@Email/@Min/@Max 不通过时抛这个异常
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException ex) {
        // getFieldError().getDefaultMessage() 就是 UserDTO 上写的 message，如"用户名不能为空"
        return Result.error(400, "参数校验失败：" + ex.getBindingResult().getFieldError().getDefaultMessage());
    }

    // 4. 业务异常：Service/Controller 主动抛的，携带 code + message
    //    用 ResponseEntity 让 HTTP 状态码也等于业务码（如 404），而不是默认的 200
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBiz(BizException ex) {
        return ResponseEntity.status(ex.getCode())
                             .body(Result.error(ex.getCode(), ex.getMessage()));
    }

    // 4.5 资源不存在：生产环境已关闭的文档端点（/doc.html、/v3/api-docs、/swagger-ui.html）访问时
    //     抛 NoHandlerFoundException，返回 404 比被兜底层当成 500 更符合 REST 语义
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<Result<Void>> handleNoHandler(NoHandlerFoundException ex) {
        return ResponseEntity.status(404).body(Result.error(404, "资源不存在"));
    }

    // 5. 兜底：其他所有没被上面捕获的异常
    //    同样用 ResponseEntity 固定返回 HTTP 500，避免内部错误被当成 200 成功（会误导监控/网关）
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleOther(Exception ex) {
        log.error("未处理的异常", ex);   // 真实项目必须打日志，便于排查；不要把异常细节返回前端
        return ResponseEntity.status(500).body(Result.error(500, "服务器内部错误"));
    }
}
