package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 会话技能冻结状态。
 */
public enum SessionSkillStatus {
    /**
     * 有效。
     */
    ACTIVE("ACTIVE"),
    /**
     * 已失效。
     */
    INVALIDATED("INVALIDATED");

    @EnumValue
    private final String code;

    SessionSkillStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static SessionSkillStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SessionSkillStatus value : values()) {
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
