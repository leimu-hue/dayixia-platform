package com.dayixia.ai.skill.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 单项提交结果状态。
 *
 * <p>独立于批次状态机，也独立于候选项解析状态；{@code NONE} 的库值为空串，表示该候选项从未提交，
 * 使「未提交」与「已提交」共用一列而不引入可空字段。
 */
public enum SkillBatchItemStatus {

    /**
     * 从未提交。
     */
    NONE(""),
    /**
     * 新建技能。
     */
    CREATED("CREATED"),
    /**
     * 覆盖同名技能且内容有变化。
     */
    UPDATED("UPDATED"),
    /**
     * 内容与平台现有版本一致，不产生新版本。
     */
    UNCHANGED("UNCHANGED"),
    /**
     * 同名冲突且未开启覆盖。
     */
    CONFLICT("CONFLICT"),
    /**
     * 解析、校验或写入失败。
     */
    FAILED("FAILED");

    @EnumValue
    private final String code;

    SkillBatchItemStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析状态。
     *
     * @param code 库值，可为空串
     * @return 对应状态；null 或未知取值返回 null
     */
    public static SkillBatchItemStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SkillBatchItemStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }

    /**
     * 是否计入成功项（新建、覆盖与无变化都视为成功写入）。
     *
     * @return 成功时为 true
     */
    public boolean isSucceeded() {
        return this == CREATED || this == UPDATED || this == UNCHANGED;
    }
}
