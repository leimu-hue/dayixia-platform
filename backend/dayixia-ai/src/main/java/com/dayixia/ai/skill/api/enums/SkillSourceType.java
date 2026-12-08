package com.dayixia.ai.skill.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import lombok.Getter;

/**
 * 技能来源类型。
 *
 * <p>{@code remote = true} 的取值共用同一个远程取源策略，新增远程类型只需新增枚举值，
 * 不需要维护第二份类型列表；出入参仍按 API 文档使用字符串，在边界转换。
 */
public enum SkillSourceType {

    /**
     * 管理员上传的 ZIP / Markdown。
     */
    UPLOAD("UPLOAD", false),
    /**
     * GitHub 仓库 / 目录 / 文件地址。
     */
    GITHUB("GITHUB", true),
    /**
     * 通用 HTTPS 直链（含 raw 单文件）。
     */
    URL("URL", true);

    @EnumValue
    private final String code;

    @Getter
    private final boolean remote;

    SkillSourceType(String code, boolean remote) {
        this.code = code;
        this.remote = remote;
    }

    /**
     * 按库值解析来源类型。
     *
     * @param code 库值，可为 null
     * @return 对应类型；null 或未知取值返回 null，由调用方按数据异常处理
     */
    public static SkillSourceType ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (SkillSourceType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    public String code() {
        return code;
    }

}
