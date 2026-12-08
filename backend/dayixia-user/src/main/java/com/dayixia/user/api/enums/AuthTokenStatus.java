package com.dayixia.user.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 刷新令牌状态。
 *
 * <p>库值固定为 1-有效 / 0-已作废，与 {@code sys_auth_token.status} 一致；作废为单向终态，
 * 业务代码不再出现 0 / 1 字面量。
 */
public enum AuthTokenStatus {

    /**
     * 有效。
     */
    ACTIVE(1),
    /**
     * 已作废（单向终态）。
     */
    REVOKED(0);

    @EnumValue
    private final int code;

    AuthTokenStatus(int code) {
        this.code = code;
    }

    /**
     * 按库值解析状态。
     *
     * @param code 库值（1 / 0），可为 null
     * @return 对应状态；null 或未知取值返回 null
     */
    public static AuthTokenStatus ofCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AuthTokenStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }

    public int code() {
        return code;
    }

    /**
     * 是否有效。
     *
     * @return 有效时为 true
     */
    public boolean isActive() {
        return this == ACTIVE;
    }
}
