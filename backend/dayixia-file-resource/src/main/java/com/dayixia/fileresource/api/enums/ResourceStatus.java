package com.dayixia.fileresource.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 文件资源生命周期状态。
 */
public enum ResourceStatus {
    WRITING("WRITING"),
    ACTIVE("ACTIVE"),
    PENDING_DELETE("PENDING_DELETE"),
    PURGED("PURGED");

    @EnumValue
    private final String code;

    ResourceStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
