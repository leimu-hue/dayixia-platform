package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 会话技能冻结失效原因。
 */
public enum SessionSkillInvalidReason {
    /**
     * 未失效。
     */
    NONE("NONE"),
    /**
     * 技能被停用。
     */
    SKILL_DISABLED("SKILL_DISABLED"),
    /**
     * 技能被删除。
     */
    SKILL_DELETED("SKILL_DELETED"),
    /**
     * 当前智能体未挂载该技能。
     */
    AGENT_UNMOUNTED("AGENT_UNMOUNTED"),
    /**
     * 冻结版本已清理过期。
     */
    VERSION_EXPIRED("VERSION_EXPIRED");

    @EnumValue
    private final String code;

    SessionSkillInvalidReason(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static SessionSkillInvalidReason ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SessionSkillInvalidReason value : values()) {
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
