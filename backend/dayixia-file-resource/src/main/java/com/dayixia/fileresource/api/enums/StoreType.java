package com.dayixia.fileresource.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 支持的物理存储类型。
 */
public enum StoreType {
    LOCAL("LOCAL");

    @EnumValue
    private final String code;

    StoreType(String code) {
        this.code = code;
    }

    public static StoreType ofCode(String code) {
        for (StoreType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }
}
