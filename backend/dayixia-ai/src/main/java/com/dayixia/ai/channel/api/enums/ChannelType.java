package com.dayixia.ai.channel.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.dayixia.common.i18n.MessageKeys;

/**
 * 渠道类型编码。
 *
 * <p>新增渠道类型追加枚举值即可；库值经 {@code @EnumValue} 映射到 code，
 * 未登记的编码由类型目录拒绝。
 */
public enum ChannelType {

    /**
     * 平台内置账号。
     */
    PLATFORM("PLATFORM", MessageKeys.CHANNEL_TYPE_PLATFORM),
    /**
     * QQ 机器人账号。
     */
    QQ("QQ", MessageKeys.CHANNEL_TYPE_QQ);

    @EnumValue
    private final String code;
    private final String messageKey;

    ChannelType(String code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    /**
     * 按库值解析渠道类型。
     *
     * @param code 库值，可为 null
     * @return 对应类型；null 或未登记返回 null
     */
    public static ChannelType ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (ChannelType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    /**
     * 库值。
     *
     * @return 渠道类型编码
     */
    public String code() {
        return code;
    }

    /**
     * 展示名消息键。
     *
     * @return 消息键
     */
    public String messageKey() {
        return messageKey;
    }
}
