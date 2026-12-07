package com.dayixia.user.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.dayixia.common.enums.EnabledStatus;

/**
 * 账号实体派生判断测试：只有状态为正常才算正常账号，null 与禁用均不算。
 */
class SysUserTest {

    @Test
    void isNormal_statusEnabled_returnsTrue() {
        assertThat(user(EnabledStatus.ENABLED).isNormal()).isTrue();
    }

    @Test
    void isNormal_statusDisabledOrMissing_returnsFalse() {
        assertThat(user(EnabledStatus.DISABLED).isNormal()).isFalse();
        assertThat(user(null).isNormal()).isFalse();
    }

    private SysUser user(EnabledStatus status) {
        SysUser user = new SysUser();
        user.setStatus(status);
        return user;
    }
}
