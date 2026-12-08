package com.dayixia.user.impl.security.login;

import com.dayixia.cache.CacheNames;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.config.AuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 登录失败限流：以「账号 + 来源地址」为键累计失败次数，达到阈值后拒绝登录，成功即清零。
 *
 * <p>计数存本地缓存，缓存项写后过期即自动解锁（窗口时长由缓存规格
 * {@link CacheNames#AUTH_LOGIN_ATTEMPT} 的 TTL 决定）；缓存不可用时放行登录，可用性优先。
 */
@Slf4j
@Component
public class LoginAttemptLimiter {

    private static final String KEY_SEPARATOR = "|";

    private final Cache attemptCache;
    private final AuthProperties authProperties;

    @Autowired
    public LoginAttemptLimiter(CacheManager cacheManager, AuthProperties authProperties) {
        Cache cache = cacheManager.getCache(CacheNames.AUTH_LOGIN_ATTEMPT);
        if (cache == null) {
            throw new IllegalStateException("Login attempt cache must be registered: " + CacheNames.AUTH_LOGIN_ATTEMPT);
        }
        this.attemptCache = cache;
        this.authProperties = authProperties;
    }

    private static String key(String account, String clientIp) {
        String normalizedAccount = account == null ? "" : account.trim().toLowerCase(Locale.ROOT);
        String source = clientIp == null ? "" : clientIp.trim();
        return normalizedAccount + KEY_SEPARATOR + source;
    }

    /**
     * 登录前置校验：失败次数已达阈值即拒绝，不再校验密码。
     *
     * @param account  登录标识（用户名或邮箱）
     * @param clientIp 来源地址
     * @throws BusinessException 超过阈值
     */
    public void assertAllowed(String account, String clientIp) {
        if (!isLimited(account, clientIp)) {
            return;
        }
        throw new BusinessException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS);
    }

    /**
     * 记录一次登录失败。
     *
     * @param account  登录标识（用户名或邮箱）
     * @param clientIp 来源地址
     */
    public void recordFailure(String account, String clientIp) {
        try {
            counter(key(account, clientIp)).incrementAndGet();
        } catch (RuntimeException e) {
            // 缓存异常不得打断登录链路：放行并留痕待排查（此处刻意收口缓存基础设施异常，
            // 编程错误同样会带堆栈打出，便于按堆栈定位）
            log.warn("Failed to record login attempt failure account={} ip={}", account, clientIp, e);
        }
    }

    /**
     * 登录成功清零，避免历史失败拖累后续登录。
     *
     * @param account  登录标识（用户名或邮箱）
     * @param clientIp 来源地址
     */
    public void clear(String account, String clientIp) {
        try {
            attemptCache.evict(key(account, clientIp));
        } catch (RuntimeException e) {
            log.warn("Failed to clear login attempt counter account={} ip={}", account, clientIp, e);
        }
    }

    private boolean isLimited(String account, String clientIp) {
        try {
            AtomicInteger counter = attemptCache.get(key(account, clientIp), AtomicInteger.class);
            return counter != null && counter.get() >= authProperties.loginAttemptThreshold();
        } catch (RuntimeException e) {
            log.warn("Failed to read login attempt counter, login allowed account={} ip={}", account, clientIp, e);
            return false;
        }
    }

    // 同键并发首次写入由缓存的「取或算」语义保证只建一个计数器
    private AtomicInteger counter(String key) {
        return attemptCache.get(key, AtomicInteger::new);
    }
}
