package com.dayixia.ai.skill.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 技能版本的发布状态。
 */
public enum SkillVersionStatus {
    /**
     * 已发布且对运行时可见。
     */
    PUBLISHED("PUBLISHED"),
    /**
     * 尚未发布的编辑版本。
     */
    EDIT("EDIT");

    @EnumValue
    private final String code;

    SkillVersionStatus(String code) {
        this.code = code;
    }

    /**
     * 按状态码查找版本状态。
     *
     * @param code 状态码
     * @return 匹配的状态；没有匹配项时返回 null
     */
    public static SkillVersionStatus ofCode(String code) {
        for (SkillVersionStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }

    /**
     * 获取持久化及接口使用的状态码。
     *
     * @return 状态码
     */
    public String code() {
        return code;
    }
}
