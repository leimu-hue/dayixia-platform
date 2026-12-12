package com.dayixia.ai.skill.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 暂存候选项解析状态。
 *
 * <p>独立于批次状态机：{@code READY} 表示说明文件可解析，{@code INVALID} 表示说明文件无法解析，
 * 后者仍在候选清单中展示，提交时该项记为失败。
 */
public enum SkillCandidateStatus {

    /**
     * 说明文件可解析。
     */
    READY("READY"),
    /**
     * 说明文件无法解析。
     */
    INVALID("INVALID");

    @EnumValue
    private final String code;

    SkillCandidateStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析状态。
     *
     * @param code 库值，可为 null
     * @return 对应状态；null 或未知取值返回 null
     */
    public static SkillCandidateStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SkillCandidateStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }
}
