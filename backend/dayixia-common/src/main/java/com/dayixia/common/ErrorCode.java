package com.dayixia.common;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码。
 *
 * <p>枚举名即国际化消息键（messages*.properties 的 key 与枚举名一一对应），
 * 数字码与 HTTP 状态见 docs/hld/用户模块-后端/05-API文档.md 全局响应码表。
 */
public enum ErrorCode {

    /** 成功。 */
    SUCCESS(0, HttpStatus.OK),
    /** 参数校验失败。 */
    PARAM_INVALID(40001, HttpStatus.BAD_REQUEST),
    /** 文件类型不支持。 */
    FILE_TYPE_NOT_SUPPORTED(40002, HttpStatus.BAD_REQUEST),
    /** 文件大小超过限制。 */
    FILE_SIZE_EXCEEDED(40003, HttpStatus.BAD_REQUEST),
    /** 未登录或登录凭证无效。 */
    NOT_LOGGED_IN(40101, HttpStatus.UNAUTHORIZED),
    /** 登录已过期。 */
    LOGIN_EXPIRED(40102, HttpStatus.UNAUTHORIZED),
    /** 账号或密码错误。 */
    LOGIN_FAILED(40103, HttpStatus.UNAUTHORIZED),
    /** 账号已被禁用。 */
    ACCOUNT_DISABLED(40104, HttpStatus.UNAUTHORIZED),
    /** 登录已失效（凭证已撤销）。 */
    TOKEN_REVOKED(40105, HttpStatus.UNAUTHORIZED),
    /** 无权限。 */
    NO_PERMISSION(40301, HttpStatus.FORBIDDEN),
    /** 不能操作自己。 */
    CANNOT_OPERATE_SELF(40302, HttpStatus.FORBIDDEN),
    /** 用户不存在。 */
    USER_NOT_FOUND(40401, HttpStatus.NOT_FOUND),
    /** 文件不存在。 */
    FILE_NOT_FOUND(40402, HttpStatus.NOT_FOUND),
    /** 用户名已存在。 */
    USERNAME_EXISTS(40901, HttpStatus.CONFLICT),
    /** 邮箱已存在。 */
    EMAIL_EXISTS(40902, HttpStatus.CONFLICT),
    /** 原密码错误。 */
    OLD_PASSWORD_WRONG(42201, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 系统繁忙，请稍后重试。 */
    SYSTEM_BUSY(50000, HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final HttpStatus httpStatus;

    ErrorCode(int code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public int code() {
        return code;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }
}
