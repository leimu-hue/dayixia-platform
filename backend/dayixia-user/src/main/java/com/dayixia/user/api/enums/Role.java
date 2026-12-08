package com.dayixia.user.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 平台角色。
 *
 * <p>code 与账号表 role 字段取值一致，用于登录凭证与出参对象；库中读写经 {@code @EnumValue}
 * 映射到 code，业务代码不再出现 "user" / "admin" 字面量。
 */
public enum Role {

    /**
     * 普通用户。
     */
    USER("user"),
    /**
     * 管理员。
     */
    ADMIN("admin");

    @EnumValue
    private final String code;

    Role(String code) {
        this.code = code;
    }

    /**
     * 按账号表角色取值解析角色。
     *
     * @param code 账号表 role 字段取值
     * @return 对应角色；未知取值按最小权限返回 {@link #USER}
     */
    public static Role ofCode(String code) {
        for (Role role : values()) {
            if (role.code.equals(code)) {
                return role;
            }
        }
        // ponytail: 未知角色按最小权限兜底，出现即说明数据异常，需同步排查来源
        return USER;
    }

    public String code() {
        return code;
    }
}
