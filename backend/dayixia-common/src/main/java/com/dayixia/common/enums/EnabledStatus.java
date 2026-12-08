package com.dayixia.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 启用状态（多表共用：账号、接入通道、模型）。
 *
 * <p>库值固定为 1-启用 / 0-停用，与各表 status 列一致；库中读写经 {@code @EnumValue} 映射，
 * 业务代码不再出现 0 / 1 字面量。
 */
public enum EnabledStatus {

    /**
     * 启用 / 正常。
     */
    ENABLED(1),
    /**
     * 停用 / 禁用。
     */
    DISABLED(0);

    @EnumValue
    private final int code;

    EnabledStatus(int code) {
        this.code = code;
    }

    /**
     * 按库值解析状态。
     *
     * @param code 库值（1 / 0），可为 null
     * @return 对应状态；null 或未知取值返回 null，由调用方按参数非法处理
     */
    public static EnabledStatus ofCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (EnabledStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }

    public int code() {
        return code;
    }

    /**
     * 是否处于启用状态。
     *
     * @return 启用时为 true
     */
    public boolean isEnabled() {
        return this == ENABLED;
    }
}
