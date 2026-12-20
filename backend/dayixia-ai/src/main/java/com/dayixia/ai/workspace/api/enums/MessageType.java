package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 持久化消息大类。
 */
public enum MessageType {
    /**
     * 用户输入。
     */
    USER_INPUT("USER_INPUT"),
    /**
     * 模型输出。
     */
    MODEL_OUTPUT("MODEL_OUTPUT"),
    /**
     * 工具结果。
     */
    TOOL_RESULT("TOOL_RESULT"),
    /**
     * 平台通知。
     */
    PLATFORM_NOTICE("PLATFORM_NOTICE");

    @EnumValue
    private final String code;

    MessageType(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static MessageType ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (MessageType value : values()) {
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
