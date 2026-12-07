package com.dayixia.user.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.dayixia.user.api.enums.AuthTokenStatus;

/**
 * 刷新令牌实体的本行派生判断测试。
 */
class SysAuthTokenTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 12, 0, 0);

    private SysAuthToken tokenWith(AuthTokenStatus status, LocalDateTime expireTime) {
        SysAuthToken token = new SysAuthToken();
        token.setStatus(status);
        token.setExpireTime(expireTime);
        return token;
    }

    @Test
    void isActive_onlyForActiveStatus() {
        assertThat(tokenWith(AuthTokenStatus.ACTIVE, NOW).isActive()).isTrue();
        assertThat(tokenWith(AuthTokenStatus.REVOKED, NOW).isActive()).isFalse();
        assertThat(tokenWith(null, NOW).isActive()).isFalse();
    }

    @Test
    void isExpired_whenExpireTimeBeforeNow() {
        assertThat(tokenWith(AuthTokenStatus.ACTIVE, NOW.minusSeconds(1)).isExpired(NOW)).isTrue();
    }

    @Test
    void isExpired_sameSecondAsNow_stillValid() {
        assertThat(tokenWith(AuthTokenStatus.ACTIVE, NOW).isExpired(NOW)).isFalse();
    }

    @Test
    void isExpired_missingExpireTime_treatedAsExpired() {
        assertThat(tokenWith(AuthTokenStatus.ACTIVE, null).isExpired(NOW)).isTrue();
    }
}
