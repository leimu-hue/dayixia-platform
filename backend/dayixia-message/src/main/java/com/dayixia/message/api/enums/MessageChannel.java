package com.dayixia.message.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 消息发送渠道。
 *
 * <p>本期仅平台渠道进入写入链路，邮件渠道只保留枚举与存储结构。
 */
public enum MessageChannel {

    /**
     * 平台站内消息。
     */
    PLATFORM("PLATFORM"),
    /**
     * 邮件（预留，本期不写入）。
     */
    EMAIL("EMAIL");

    @EnumValue
    private final String code;

    MessageChannel(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
