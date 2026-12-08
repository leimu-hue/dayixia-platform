package com.dayixia.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 业务错误码。
 *
 * <p>枚举名即国际化消息键（messages*.properties 的 key 与枚举名一一对应），
 * 数字码与 HTTP 状态见各模块 docs/hld/*-后端/05-API文档.md 的全局响应码表。
 */
@Getter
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
    /** 续期凭据无效（摘要不存在、已过期或已作废）。 */
    REFRESH_TOKEN_INVALID(40106, HttpStatus.UNAUTHORIZED),
    /** 无权限。 */
    NO_PERMISSION(40301, HttpStatus.FORBIDDEN),
    /** 不能操作自己。 */
    CANNOT_OPERATE_SELF(40302, HttpStatus.FORBIDDEN),
    /** 用户不存在。 */
    USER_NOT_FOUND(40401, HttpStatus.NOT_FOUND),
    /** 文件不存在。 */
    FILE_NOT_FOUND(40402, HttpStatus.NOT_FOUND),
    /** 接入通道不存在。 */
    AI_CHANNEL_NOT_FOUND(40403, HttpStatus.NOT_FOUND),
    /** 模型不存在。 */
    AI_MODEL_NOT_FOUND(40404, HttpStatus.NOT_FOUND),
    /** 数据已存在（唯一约束冲突的通用兜底，不区分具体字段）。 */
    DATA_CONFLICT(40900, HttpStatus.CONFLICT),
    /** 用户名已存在。 */
    USERNAME_EXISTS(40901, HttpStatus.CONFLICT),
    /** 邮箱已存在。 */
    EMAIL_EXISTS(40902, HttpStatus.CONFLICT),
    /** 通道名称已存在。 */
    AI_CHANNEL_NAME_EXISTS(40903, HttpStatus.CONFLICT),
    /** 该通道下模型标识已存在。 */
    AI_MODEL_KEY_EXISTS(40904, HttpStatus.CONFLICT),
    /** 通道下仍有模型，不能删除。 */
    AI_CHANNEL_NOT_EMPTY(40905, HttpStatus.CONFLICT),
    /** 原密码错误。 */
    OLD_PASSWORD_WRONG(42201, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 默认模型不能停用或删除。 */
    AI_DEFAULT_MODEL_PROTECTED(42202, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 通道下存在默认模型，请先切换默认模型。 */
    AI_CHANNEL_HAS_DEFAULT_MODEL(42203, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 默认模型必须支持文本输出。 */
    AI_MODEL_OUTPUT_TEXT_REQUIRED(42204, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 仅支持文本输出的模型可以连通性测试。 */
    AI_MODEL_NOT_TESTABLE(42205, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 模型或所属通道未启用。 */
    AI_MODEL_NOT_AVAILABLE(42206, HttpStatus.UNPROCESSABLE_ENTITY),
    /** 登录尝试过于频繁。 */
    LOGIN_TOO_MANY_ATTEMPTS(42901, HttpStatus.TOO_MANY_REQUESTS),
    /** 系统繁忙，请稍后重试。 */
    SYSTEM_BUSY(50000, HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final HttpStatus httpStatus;

    ErrorCode(int code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }
}
