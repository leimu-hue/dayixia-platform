package com.dayixia.common.exception;

import com.dayixia.common.ErrorCode;
import lombok.Getter;

/**
 * 业务异常。
 *
 * <p>携带错误码与国际化消息插值参数，用户可见文案由全局异常处理器经 MessageSource 解析；
 * 底层异常转换必须把原始异常作为 cause 传入，避免丢失堆栈。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final transient Object[] args;

    public BusinessException(ErrorCode errorCode, Object... args) {
        super(errorCode.name());
        this.errorCode = errorCode;
        this.args = args;
    }

    public BusinessException(ErrorCode errorCode, Throwable cause, Object... args) {
        super(errorCode.name(), cause);
        this.errorCode = errorCode;
        this.args = args;
    }

}
