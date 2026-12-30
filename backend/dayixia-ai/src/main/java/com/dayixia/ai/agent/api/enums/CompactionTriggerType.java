package com.dayixia.ai.agent.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 智能体上下文压缩触发方式。
 */
public enum CompactionTriggerType {
    /**
     * 按模型最大上下文百分比触发。
     */
    CONTEXT_PERCENT("CONTEXT_PERCENT"),
    /**
     * 按预估 token 数量触发。
     */
    TOKEN_COUNT("TOKEN_COUNT");

    @EnumValue
    private final String code;

    CompactionTriggerType(String code) {
        this.code = code;
    }

    public static CompactionTriggerType ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (CompactionTriggerType value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }
}
