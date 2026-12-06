package com.dayixia.user.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 账号实体派生判断测试：只有状态为正常才算正常账号，null 与禁用均不算。
 */
class SysUserTest {

    @Test
    void isNormal_statusNormal_returnsTrue() {
        assertThat(user(SysUser.STATUS_NORMAL).isNormal()).isTrue();
    }

    @Test
    void isNormal_statusDisabledOrMissing_returnsFalse() {
        assertThat(user(SysUser.STATUS_DISABLED).isNormal()).isFalse();
        assertThat(user(null).isNormal()).isFalse();
    }

    private SysUser user(Integer status) {
        SysUser user = new SysUser();
        user.setStatus(status);
        return user;
    }
}
