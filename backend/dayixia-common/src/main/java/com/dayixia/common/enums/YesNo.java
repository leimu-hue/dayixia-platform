package com.dayixia.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 是否标记（布尔语义列的枚举形态）。
 *
 * <p>库值固定为 1-是 / 0-否，用于 `is_default` 这类标记列；逻辑删除列 `is_deleted`
 * 由 MyBatis-Plus 的 {@code @TableLogic} 托管，不在本枚举取值范围。
 */
public enum YesNo {

    /**
     * 是。
     */
    YES(1),
    /**
     * 否。
     */
    NO(0);

    @EnumValue
    private final int code;

    YesNo(int code) {
        this.code = code;
    }

    /**
     * 按库值解析标记。
     *
     * @param code 库值（1 / 0），可为 null
     * @return 对应标记；null 或未知取值返回 null
     */
    public static YesNo ofCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (YesNo flag : values()) {
            if (flag.code == code) {
                return flag;
            }
        }
        return null;
    }

    public int code() {
        return code;
    }

    /**
     * 是否为「是」。
     *
     * @return 标记为是时为 true
     */
    public boolean isYes() {
        return this == YES;
    }
}
