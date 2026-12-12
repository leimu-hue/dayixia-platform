package com.dayixia.fileresource.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum CleanupStatus {
    PENDING("PENDING"),
    RETRY("RETRY"),
    DONE("DONE");

    @EnumValue
    private final String code;

    CleanupStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static CleanupStatus ofCode(String code) {
        for (CleanupStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
