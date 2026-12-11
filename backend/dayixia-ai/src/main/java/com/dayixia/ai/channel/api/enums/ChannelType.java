package com.dayixia.ai.channel.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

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
    PLATFORM("PLATFORM"),
    /**
     * QQ 机器人账号。
     */
    QQ("QQ");

    @EnumValue
    private final String code;

    ChannelType(String code) {
        this.code = code;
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
}
