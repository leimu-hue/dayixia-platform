package com.dayixia.ai.workspace.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 项目初始内容来源。
 */
public enum ProjectInitSource {
    /**
     * 空白项目。
     */
    BLANK("BLANK"),
    /**
     * 上传 zip 导入。
     */
    ZIP("ZIP"),
    /**
     * GitHub 公开仓库导入。
     */
    GITHUB("GITHUB");

    @EnumValue
    private final String code;

    ProjectInitSource(String code) {
        this.code = code;
    }

    /**
     * 按库值解析枚举；null 或未知取值返回 null。
     *
     * @param code 库值
     * @return 对应枚举，未知返回 null
     */
    public static ProjectInitSource ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (ProjectInitSource value : values()) {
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
