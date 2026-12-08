package com.dayixia.user.api.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 角色枚举的库值映射测试。
 */
class RoleTest {

    /**
     * sys_user.role 列宽。
     */
    private static final int ROLE_COLUMN_LENGTH = 20;

    @Test
    void code_matchesDatabaseValues() {
        assertThat(Role.USER.code()).isEqualTo("user");
        assertThat(Role.ADMIN.code()).isEqualTo("admin");
    }

    @Test
    void ofCode_roundTripsEveryValue() {
        for (Role role : Role.values()) {
            assertThat(Role.ofCode(role.code())).isSameAs(role);
        }
    }

    @Test
    void ofCode_unknown_fallsBackToLeastPrivilege() {
        assertThat(Role.ofCode(null)).isEqualTo(Role.USER);
        assertThat(Role.ofCode("root")).isEqualTo(Role.USER);
    }

    @Test
    void code_fitsColumnWidth() {
        for (Role role : Role.values()) {
            assertThat(role.code().length()).isLessThanOrEqualTo(ROLE_COLUMN_LENGTH);
        }
    }
}
