package com.dayixia.user.impl.security.token;

import com.dayixia.cache.CacheNames;
import com.dayixia.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 凭证撤销登记与判定测试：凭证级黑名单优先 + 账号令牌版本比较。
 */
@ExtendWith(MockitoExtension.class)
class TokenRevocationServiceTest {

    @Mock
    private UserMapper userMapper;

    private TokenRevocationService revocationService;

    @BeforeEach
    void setUp() {
        CacheManager cacheManager = new ConcurrentMapCacheManager(CacheNames.AUTH_TOKEN_REVOKED);
        revocationService = new TokenRevocationService(cacheManager, userMapper);
    }

    @Test
    void revokeToken_marksOnlyThatTokenRevoked() {
        revocationService.revokeToken("jti-1");

        assertThat(revocationService.isRevoked(1L, "jti-1", 0L)).isTrue();
        verify(userMapper, never()).selectAuthVersionById(any());
    }

    @Test
    void revokeToken_repeatedCall_isIdempotent() {
        revocationService.revokeToken("jti-1");
        revocationService.revokeToken("jti-1");

        assertThat(revocationService.isRevoked(1L, "jti-1", 0L)).isTrue();
    }

    @Test
    void isRevoked_matchingVersion_passes() {
        when(userMapper.selectAuthVersionById(1L)).thenReturn(3L);

        assertThat(revocationService.isRevoked(1L, "jti-2", 3L)).isFalse();
    }

    @Test
    void isRevoked_mismatchedVersion_rejects() {
        when(userMapper.selectAuthVersionById(1L)).thenReturn(3L);

        assertThat(revocationService.isRevoked(1L, "jti-2", 2L)).isTrue();
    }

    @Test
    void isRevoked_missingAccount_rejectedAsRevoked() {
        when(userMapper.selectAuthVersionById(1L)).thenReturn(null);

        assertThat(revocationService.isRevoked(1L, "jti-2", 0L)).isTrue();
    }

    @Test
    void revokeUser_incrementsVersionWithOperatorAudit() {
        when(userMapper.incrementAuthVersion(eq(1L), eq(7L), any())).thenReturn(1);

        revocationService.revokeUser(1L, 7L);

        verify(userMapper).incrementAuthVersion(eq(1L), eq(7L), any());
    }

    @Test
    void revokeUser_nullOperatorUsesSystemOperator() {
        when(userMapper.incrementAuthVersion(eq(1L), eq(0L), any())).thenReturn(1);

        revocationService.revokeUser(1L, null);

        verify(userMapper).incrementAuthVersion(eq(1L), eq(0L), any());
    }

    @Test
    void revokeUser_nullUserId_isNoOp() {
        revocationService.revokeUser(null, 7L);

        verifyNoInteractions(userMapper);
    }

    @Test
    void isRevoked_missingOrNegativeClaims_rejected() {
        assertThatThrownBy(() -> revocationService.isRevoked(1L, null, 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> revocationService.isRevoked(1L, "jti-1", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> revocationService.isRevoked(1L, "jti-1", -1L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_missingRevocationCache_failsFast() {
        CacheManager strictCacheManager = mock(CacheManager.class);

        assertThatThrownBy(() -> new TokenRevocationService(strictCacheManager, userMapper))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(CacheNames.AUTH_TOKEN_REVOKED);
    }
}
