package com.dayixia.ai.skill.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 暂存批次用途。
 *
 * <p>{@code IMPORT} 是管理员导入批次，占活跃槽位并出现在「继续上次准备」；{@code RESYNC} 是
 * 重新同步的一次性批次，写 {@code resync:<批次ID>} 不占槽、不进列表，同步结束即置为已放弃。
 */
public enum SkillBatchPurpose {

    /**
     * 管理员导入批次。
     */
    IMPORT("IMPORT"),
    /**
     * 重新同步的一次性批次。
     */
    RESYNC("RESYNC");

    @EnumValue
    private final String code;

    SkillBatchPurpose(String code) {
        this.code = code;
    }

    /**
     * 按库值解析用途。
     *
     * @param code 库值，可为 null
     * @return 对应用途；null 或未知取值返回 null
     */
    public static SkillBatchPurpose ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SkillBatchPurpose purpose : values()) {
            if (purpose.code.equals(code)) {
                return purpose;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }
}
