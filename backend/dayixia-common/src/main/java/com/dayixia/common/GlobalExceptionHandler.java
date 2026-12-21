package com.dayixia.common;

import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 全局异常处理器。
 *
 * <p>业务异常经 {@link MessageHelper} 按 locale 解析为统一响应结构；
 * 日志记录错误码与插值参数（英文、参数化），不记录解析后的本地化文本。
 */
@Slf4j
@RequiredArgsConstructor
@RestControllerAdvice
public class GlobalExceptionHandler {

    private final MessageHelper messageHelper;

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException e, Locale locale) {
        log.warn("Business error errorCode={} args={}", e.getErrorCode(), Arrays.toString(e.getArgs()));
        return build(e.getErrorCode(), e.getArgs(), locale);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Void>> handleBeanValidation(MethodArgumentNotValidException e, Locale locale) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Request bean validation failed detail={}", detail);
        return build(ErrorCode.PARAM_INVALID, new Object[]{detail}, locale);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Result<Void>> handleMethodValidation(HandlerMethodValidationException e, Locale locale) {
        log.warn("Request method validation failed errorCount={} detail={}", e.getAllErrors().size(), e.getMessage());
        return build(ErrorCode.PARAM_INVALID, new Object[]{"request"}, locale);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleUnreadableBody(HttpMessageNotReadableException e, Locale locale) {
        BusinessException business = findBusinessException(e.getCause());
        if (business != null) {
            return build(business.getErrorCode(), business.getArgs(), locale);
        }
        log.warn("Unreadable request body");
        return build(ErrorCode.PARAM_INVALID, new Object[]{"body"}, locale);
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<Result<Void>> handleMalformedParameter(Exception e, Locale locale) {
        log.warn("Malformed request parameter type={} detail={}", e.getClass().getSimpleName(), e.getMessage());
        return build(ErrorCode.PARAM_INVALID, new Object[]{"request"}, locale);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e, Locale locale) {
        log.warn("Upload size exceeded maxUploadSize={}", e.getMaxUploadSize());
        return build(ErrorCode.FILE_SIZE_EXCEEDED, new Object[0], locale);
    }

    /**
     * 未映射的 URI 按 404 返回：已下线的接口与拼错的路径都属于这一类，不能被兜底成 500。
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class,
            HttpRequestMethodNotSupportedException.class})
    public ResponseEntity<Result<Void>> handleNotMapped(Exception e, Locale locale) {
        log.warn("No handler mapped path={}", e.getMessage());
        return build(ErrorCode.API_NOT_FOUND, new Object[0], locale);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnknown(Exception e, Locale locale) {
        log.error("Unexpected system error", e);
        return build(ErrorCode.SYSTEM_BUSY, new Object[0], locale);
    }

    private ResponseEntity<Result<Void>> build(ErrorCode errorCode, Object[] args, Locale locale) {
        String message = messageHelper.getForLocale(errorCode, locale, args);
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(Result.error(errorCode, message));
    }

    private BusinessException findBusinessException(Throwable cause) {
        Throwable current = cause;
        for (int depth = 0; current != null && depth < 5; depth++) {
            if (current instanceof BusinessException businessException) {
                return businessException;
            }
            current = current.getCause();
        }
        return null;
    }
}
