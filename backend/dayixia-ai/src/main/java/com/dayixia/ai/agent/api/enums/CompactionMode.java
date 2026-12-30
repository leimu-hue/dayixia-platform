package com.dayixia.ai.agent.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 智能体上下文压缩方式。
 */
public enum CompactionMode {
    /**
     * 窗口压缩：仅保留最近若干条消息。
     */
    WINDOW("WINDOW"),
    /**
     * 模型摘要压缩：对窗口前历史生成摘要。
     */
    MODEL_SUMMARY("MODEL_SUMMARY");

    @EnumValue
    private final String code;

    CompactionMode(String code) {
        this.code = code;
    }

    public static CompactionMode ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (CompactionMode value : values()) {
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
