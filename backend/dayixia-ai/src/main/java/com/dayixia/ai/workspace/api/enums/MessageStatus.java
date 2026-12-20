package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 消息状态。
 */
public enum MessageStatus {
    /**
     * 生成中。
     */
    STREAMING("STREAMING"),
    /**
     * 成功。
     */
    SUCCESS("SUCCESS"),
    /**
     * 失败。
     */
    FAILED("FAILED");

    @EnumValue
    private final String code;

    MessageStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static MessageStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (MessageStatus value : values()) {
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
