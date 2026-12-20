package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 项目目录清理状态。
 */
public enum DataPurgeStatus {
    /**
     * 无需清理。
     */
    NONE("NONE"),
    /**
     * 待清理。
     */
    PENDING("PENDING"),
    /**
     * 清理完成。
     */
    DONE("DONE"),
    /**
     * 清理失败待重试。
     */
    FAILED("FAILED");

    @EnumValue
    private final String code;

    DataPurgeStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static DataPurgeStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (DataPurgeStatus value : values()) {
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
