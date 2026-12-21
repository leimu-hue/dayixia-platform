package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.dayixia.common.i18n.MessageKeys;

/**
 * 会话技能冻结失效原因。
 */
public enum SessionSkillInvalidReason {
    /**
     * 未失效。
     */
    NONE("NONE", null),
    /**
     * 技能被停用。
     */
    SKILL_DISABLED("SKILL_DISABLED", MessageKeys.SKILL_INVALIDATED_SKILL_DISABLED),
    /**
     * 技能被删除。
     */
    SKILL_DELETED("SKILL_DELETED", MessageKeys.SKILL_INVALIDATED_SKILL_DELETED),
    /**
     * 当前智能体未挂载该技能。
     */
    AGENT_UNMOUNTED("AGENT_UNMOUNTED", MessageKeys.SKILL_INVALIDATED_AGENT_UNMOUNTED),
    /**
     * 冻结版本已清理过期。
     */
    VERSION_EXPIRED("VERSION_EXPIRED", MessageKeys.SKILL_INVALIDATED_VERSION_EXPIRED);

    @EnumValue
    private final String code;
    private final String messageKey;

    SessionSkillInvalidReason(String code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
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

    /**
     * 通知文案消息键；未失效原因返回 null。
     *
     * @return 消息键
     */
    public String messageKey() {
        return messageKey;
    }
}
