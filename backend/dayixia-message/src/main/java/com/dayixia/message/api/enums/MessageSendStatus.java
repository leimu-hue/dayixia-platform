package com.dayixia.message.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 消息发送状态。
 */
public enum MessageSendStatus {

    /**
     * 待发送。
     */
    PENDING(0),
    /**
     * 已发送。
     */
    SENT(1),
    /**
     * 发送失败。
     */
    FAILED(2);

    @EnumValue
    private final int code;

    MessageSendStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
