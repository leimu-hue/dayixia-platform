package com.dayixia.user.impl.security.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import com.dayixia.cache.CacheNames;
import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.config.AuthProperties;

/**
 * 登录失败限流测试（对应令牌治理 T3）。
 */
class LoginAttemptLimiterTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";
    private static final String ACCOUNT = "dayixia_001";
    private static final String CLIENT_IP = "127.0.0.1";

    private LoginAttemptLimiter limiter(int threshold) {
        return new LoginAttemptLimiter(new ConcurrentMapCacheManager(CacheNames.AUTH_LOGIN_ATTEMPT),
                new AuthProperties(SECRET, 900L, 2_592_000L, threshold, false));
    }

    @Test
    void belowThreshold_allowsLogin() {
        LoginAttemptLimiter limiter = limiter(5);
        for (int i = 0; i < 4; i++) {
            limiter.recordFailure(ACCOUNT, CLIENT_IP);
        }

        assertThatCode(() -> limiter.assertAllowed(ACCOUNT, CLIENT_IP)).doesNotThrowAnyException();
    }

    @Test
    void reachingThreshold_rejectsLogin() {
        LoginAttemptLimiter limiter = limiter(5);
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure(ACCOUNT, CLIENT_IP);
        }

        assertThatThrownBy(() -> limiter.assertAllowed(ACCOUNT, CLIENT_IP))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS));
    }

    @Test
    void successClearsCounter() {
        LoginAttemptLimiter limiter = limiter(5);
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure(ACCOUNT, CLIENT_IP);
        }

        limiter.clear(ACCOUNT, CLIENT_IP);

        assertThatCode(() -> limiter.assertAllowed(ACCOUNT, CLIENT_IP)).doesNotThrowAnyException();
        // 清零后重新累计，不会继承历史失败次数
        limiter.recordFailure(ACCOUNT, CLIENT_IP);
        assertThatCode(() -> limiter.assertAllowed(ACCOUNT, CLIENT_IP)).doesNotThrowAnyException();
    }

    @Test
    void accountNormalized_caseAndBlankInsensitive() {
        LoginAttemptLimiter limiter = limiter(2);
        limiter.recordFailure("Dayixia_001", CLIENT_IP);
        limiter.recordFailure("  DAYIXIA_001  ", CLIENT_IP);

        assertThatThrownBy(() -> limiter.assertAllowed("dayixia_001", CLIENT_IP))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS));
    }

    @Test
    void otherSourceAddress_notAffected() {
        LoginAttemptLimiter limiter = limiter(2);
        limiter.recordFailure(ACCOUNT, CLIENT_IP);
        limiter.recordFailure(ACCOUNT, CLIENT_IP);

        assertThatCode(() -> limiter.assertAllowed(ACCOUNT, "10.0.0.9")).doesNotThrowAnyException();
    }

    @Test
    void missingCache_failsFast() {
        CacheManager cacheManager = mock(CacheManager.class);
        when(cacheManager.getCache(CacheNames.AUTH_LOGIN_ATTEMPT)).thenReturn(null);

        assertThatThrownBy(() -> new LoginAttemptLimiter(cacheManager,
                new AuthProperties(SECRET, 900L, 2_592_000L, 5, false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(CacheNames.AUTH_LOGIN_ATTEMPT);
    }

    @Test
    void cacheFailure_degradesToAllowLogin() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(CacheNames.AUTH_LOGIN_ATTEMPT)).thenReturn(cache);
        when(cache.get(any(), eq(AtomicInteger.class))).thenThrow(new IllegalStateException("cache down"));
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(cacheManager,
                new AuthProperties(SECRET, 900L, 2_592_000L, 5, false));

        // 缓存不可用时可用性优先：限流放行，计数与清零不抛出
        assertThatCode(() -> limiter.assertAllowed(ACCOUNT, CLIENT_IP)).doesNotThrowAnyException();
        assertThatCode(() -> limiter.recordFailure(ACCOUNT, CLIENT_IP)).doesNotThrowAnyException();
        assertThatCode(() -> limiter.clear(ACCOUNT, CLIENT_IP)).doesNotThrowAnyException();
    }
}
