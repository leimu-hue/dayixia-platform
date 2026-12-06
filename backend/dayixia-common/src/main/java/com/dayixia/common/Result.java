package com.dayixia.common;

/**
 * 统一响应结构。
 *
 * <p>成功时 code 为 0、msg 为空串；错误时 code 与 msg 见全局响应码表。
 */
public record Result<T>(long code, String msg, T data) {

    public static <T> Result<T> ok(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), "", data);
    }

    public static Result<Void> ok() {
        return ok(null);
    }

    public static Result<Void> error(ErrorCode errorCode, String msg) {
        return new Result<>(errorCode.getCode(), msg, null);
    }
}
