package com.dayixia.user.entity;

import com.dayixia.user.api.enums.UserStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 账号实体派生判断测试：只有状态为正常才算正常账号。
 */
class SysUserTest {

    @Test
    void isNormal_statusNormal_returnsTrue() {
        assertThat(user(UserStatus.NORMAL).isNormal()).isTrue();
    }

    @Test
    void isNormal_otherOrMissingStatus_returnsFalse() {
        assertThat(user(UserStatus.DISABLED).isNormal()).isFalse();
        assertThat(user(UserStatus.PENDING).isNormal()).isFalse();
        assertThat(user(UserStatus.REJECTED).isNormal()).isFalse();
        assertThat(user(null).isNormal()).isFalse();
    }

    private SysUser user(UserStatus status) {
        SysUser user = new SysUser();
        user.setStatus(status);
        return user;
    }
}
