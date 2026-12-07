package com.dayixia.user.api.enums;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 刷新令牌状态枚举的库值映射测试。
 */
class AuthTokenStatusTest {

    @Test
    void code_matchesDatabaseValues() {
        assertThat(AuthTokenStatus.ACTIVE.code()).isEqualTo(1);
        assertThat(AuthTokenStatus.REVOKED.code()).isZero();
    }

    @Test
    void ofCode_roundTripsEveryValue() {
        for (AuthTokenStatus status : AuthTokenStatus.values()) {
            assertThat(AuthTokenStatus.ofCode(status.code())).isSameAs(status);
        }
    }

    @Test
    void ofCode_nullOrUnknown_returnsNull() {
        assertThat(AuthTokenStatus.ofCode(null)).isNull();
        assertThat(AuthTokenStatus.ofCode(2)).isNull();
    }

    @Test
    void isActive_onlyForActive() {
        assertThat(AuthTokenStatus.ACTIVE.isActive()).isTrue();
        assertThat(AuthTokenStatus.REVOKED.isActive()).isFalse();
    }
}
