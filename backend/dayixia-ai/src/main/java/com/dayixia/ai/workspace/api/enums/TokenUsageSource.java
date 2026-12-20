package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * token 用量来源。
 */
public enum TokenUsageSource {
    /**
     * 上游返回的实际用量。
     */
    REPORTED("REPORTED"),
    /**
     * 应用估算用量。
     */
    ESTIMATED("ESTIMATED"),
    /**
     * 上游未提供且未估算。
     */
    UNAVAILABLE("UNAVAILABLE");

    @EnumValue
    private final String code;

    TokenUsageSource(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static TokenUsageSource ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (TokenUsageSource value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    /**
     * 取库值。
     *
     * @return 库值
     */
    public String code() {
        return code;
    }
}
