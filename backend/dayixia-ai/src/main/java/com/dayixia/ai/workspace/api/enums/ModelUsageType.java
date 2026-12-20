package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 模型调用用途。
 */
public enum ModelUsageType {
    /**
     * 普通对话。
     */
    CHAT("CHAT"),
    /**
     * 上下文压缩。
     */
    CONTEXT_COMPACTION("CONTEXT_COMPACTION");

    @EnumValue
    private final String code;

    ModelUsageType(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static ModelUsageType ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (ModelUsageType value : values()) {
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
