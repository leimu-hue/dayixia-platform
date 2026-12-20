package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 项目初始内容状态。
 */
public enum ProjectInitStatus {
    /**
     * 导入中。
     */
    IMPORTING("IMPORTING"),
    /**
     * 已就绪。
     */
    READY("READY"),
    /**
     * 导入失败。
     */
    FAILED("FAILED");

    @EnumValue
    private final String code;

    ProjectInitStatus(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static ProjectInitStatus ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (ProjectInitStatus value : values()) {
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
