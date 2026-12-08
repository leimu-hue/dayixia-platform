package com.dayixia.user.impl.security.token;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * 凭证撤销登记与判定测试（对应测试计划 2.4）。
 */
class TokenRevocationServiceTest {

    /**
     * 固定当前时刻，秒粒度边界用例基准。
     */
    private static final Instant NOW = Instant.parse("2026-12-04T10:00:05Z");

    private TokenRevocationService revocationService;

    private static Date issuedAt(long epochSecondOffset) {
        return Date.from(Instant.ofEpochSecond(NOW.getEpochSecond() + epochSecondOffset));
    }

    @BeforeEach
    void setUp() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();
        revocationService = new TokenRevocationService(cacheManager, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void revokeToken_marksOnlyThatTokenRevoked() {
        revocationService.revokeToken("jti-1");

        assertThat(revocationService.isRevoked(1L, "jti-1", issuedAt(-10))).isTrue();
        assertThat(revocationService.isRevoked(1L, "jti-2", issuedAt(-10))).isFalse();
        assertThat(revocationService.isRevoked(2L, "jti-2", issuedAt(-10))).isFalse();
    }

    @Test
    void revokeToken_repeatedCall_isIdempotent() {
        revocationService.revokeToken("jti-1");
        revocationService.revokeToken("jti-1");

        assertThat(revocationService.isRevoked(1L, "jti-1", issuedAt(-10))).isTrue();
    }

    @Test
    void revokeToken_blankTokenId_isNoop() {
        revocationService.revokeToken(null);
        revocationService.revokeToken("");

        assertThat(revocationService.isRevoked(1L, null, issuedAt(-10))).isFalse();
    }

    @Test
    void revokeUser_revokesTokensIssuedBeforeRevocation() {
        revocationService.revokeUser(1L);

        assertThat(revocationService.isRevoked(1L, "jti-old", issuedAt(-10))).isTrue();
    }

    @Test
    void revokeUser_keepsTokensIssuedAfterRevocation() {
        revocationService.revokeUser(1L);

        assertThat(revocationService.isRevoked(1L, "jti-new", issuedAt(10))).isFalse();
    }

    @Test
    void isRevoked_tokenIssuedInSameSecond_passes() {
        revocationService.revokeUser(1L);

        // 严格早于比较：同一秒签发的凭证放行，撤销最迟 1 秒内生效
        assertThat(revocationService.isRevoked(1L, "jti-same-second", issuedAt(0))).isFalse();
    }

    @Test
    void isRevoked_legacyTokenWithoutTokenId_skipsBlacklistOnly() {
        revocationService.revokeToken("jti-1");

        assertThat(revocationService.isRevoked(1L, null, issuedAt(-10))).isFalse();

        revocationService.revokeUser(1L);

        assertThat(revocationService.isRevoked(1L, null, issuedAt(-10))).isTrue();
    }

    @Test
    void isRevoked_withoutAnyRecord_passes() {
        assertThat(revocationService.isRevoked(1L, "jti-1", issuedAt(-10))).isFalse();
    }

    @Test
    void constructor_missingRevocationCaches_failsFast() {
        CacheManager strictCacheManager = mock(CacheManager.class);

        assertThatThrownBy(() -> new TokenRevocationService(strictCacheManager, Clock.fixed(NOW, ZoneOffset.UTC)))
                .isInstanceOf(IllegalStateException.class);
    }
}
