package com.dayixia.fileresource.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 调用方登记清理时提供的低敏原因代码。
 */
public enum CleanupReason {
    SKILL_PACKAGE("SKILL_PACKAGE"),
    SKILL_VERSION("SKILL_VERSION"),
    USER_AVATAR("USER_AVATAR"),
    COMPENSATION("COMPENSATION"),
    OTHER("OTHER");

    @EnumValue
    private final String code;

    CleanupReason(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
