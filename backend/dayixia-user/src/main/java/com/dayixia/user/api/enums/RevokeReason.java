package com.dayixia.user.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 刷新令牌作废原因。
 *
 * <p>库值即枚举的 code（{@code sys_auth_token.revoke_reason}，varchar(32)），未作废时为
 * {@link #NONE}（空串），与建表口径一致；业务代码不再出现原因字符串字面量。
 */
public enum RevokeReason {

    /**
     * 未作废，库中存空串。
     */
    NONE(""),
    /**
     * 正常轮换。
     */
    ROTATE("ROTATE"),
    /**
     * 主动登出。
     */
    LOGOUT("LOGOUT"),
    /**
     * 重放检测命中。
     */
    REUSE("REUSE"),
    /**
     * 过期清理时标记。
     */
    EXPIRED("EXPIRED"),
    /**
     * 修改密码。
     */
    PASSWORD_CHANGED("PASSWORD_CHANGED"),
    /**
     * 账号被禁用。
     */
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    RevokeReason(String code) {
        this.code = code;
    }

    /**
     * 按库值解析原因。
     *
     * @param code 库值，可为 null
     * @return 对应原因；null 按未作废处理，未知取值返回 {@link #NONE}（历史脏数据不阻断读链路）
     */
    public static RevokeReason ofCode(String code) {
        if (code == null || code.isBlank()) {
            return NONE;
        }
        for (RevokeReason reason : values()) {
            if (reason.code.equals(code)) {
                return reason;
            }
        }
        return NONE;
    }

    public String code() {
        return code;
    }
}
