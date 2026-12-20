package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 平台通知子类型；新增类型只扩展枚举，无需迁移。
 */
public enum PlatformNoticeType {
    /**
     * 非平台通知消息的占位值。
     */
    NONE("NONE"),
    /**
     * 对话生成失败。
     */
    CHAT_FAILED("CHAT_FAILED"),
    /**
     * 智能体发生变更。
     */
    AGENT_CHANGED("AGENT_CHANGED"),
    /**
     * 默认模型发生变更。
     */
    DEFAULT_MODEL_CHANGED("DEFAULT_MODEL_CHANGED"),
    /**
     * 会话技能冻结失效。
     */
    SKILL_INVALIDATED("SKILL_INVALIDATED");

    @EnumValue
    private final String code;

    PlatformNoticeType(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static PlatformNoticeType ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (PlatformNoticeType value : values()) {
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
