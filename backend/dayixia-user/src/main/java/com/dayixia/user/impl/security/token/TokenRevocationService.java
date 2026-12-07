package com.dayixia.user.impl.security.token;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import com.dayixia.cache.CacheNames;

import lombok.extern.slf4j.Slf4j;

/**
 * 登录凭证撤销登记与判定（撤销机制唯一出入口）。
 *
 * <p>两级撤销：凭证级黑名单仅失效单个凭证（登出）；用户级撤销时间戳失效该用户
 * 此前签发的全部凭证（改密码、禁用账号）。判定为本地缓存查表与秒级时间比较，
 * 不回查数据库；条目按缓存过期规格自然淘汰。
 */
@Slf4j
@Component
public class TokenRevocationService {

    private final Cache tokenRevokedCache;
    private final Cache userRevokedAtCache;
    private final Clock clock;

    @Autowired
    public TokenRevocationService(CacheManager cacheManager) {
        this(cacheManager, Clock.systemUTC());
    }

    // 仅测试可见：注入固定时钟，避免同秒边界用例依赖真实时间
    TokenRevocationService(CacheManager cacheManager, Clock clock) {
        Cache tokenRevoked = cacheManager.getCache(CacheNames.AUTH_TOKEN_REVOKED);
        Cache userRevokedAt = cacheManager.getCache(CacheNames.USER_REVOKED_AT);
        if (tokenRevoked == null || userRevokedAt == null) {
            throw new IllegalStateException("Revocation caches must be registered: "
                    + CacheNames.AUTH_TOKEN_REVOKED + ", " + CacheNames.USER_REVOKED_AT);
        }
        this.tokenRevokedCache = tokenRevoked;
        this.userRevokedAtCache = userRevokedAt;
        this.clock = clock;
    }

    /**
     * 凭证级撤销：仅失效指定凭证（登出）。
     *
     * @param tokenId 凭证唯一标识；为空时无操作
     */
    public void revokeToken(String tokenId) {
        if (tokenId == null || tokenId.isBlank()) {
            return;
        }
        tokenRevokedCache.put(tokenId, Boolean.TRUE);
        log.info("Token revoked tokenId={}", tokenId);
    }

    /**
     * 用户级撤销：失效该用户此前签发的全部凭证（改密码、禁用账号）。
     *
     * @param userId 用户 ID；为空时无操作
     */
    public void revokeUser(Long userId) {
        if (userId == null) {
            return;
        }
        // JWT 签发时间为秒粒度，撤销时间同样截断到秒，比较口径一致
        Instant revokedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        userRevokedAtCache.put(userId, revokedAt);
        log.info("User tokens revoked userId={} revokedAt={}", userId, revokedAt);
    }

    /**
     * 撤销判定：凭证级黑名单优先，其次用户级时间戳。
     *
     * @param userId   用户 ID
     * @param tokenId  凭证唯一标识（存量凭证为空）
     * @param issuedAt 凭证签发时间（存量凭证为空）
     * @return true 表示已撤销，须拒绝
     */
    public boolean isRevoked(Long userId, String tokenId, Date issuedAt) {
        if (tokenId != null && tokenRevokedCache.get(tokenId) != null) {
            return true;
        }
        if (userId == null || issuedAt == null) {
            return false;
        }
        Cache.ValueWrapper wrapper = userRevokedAtCache.get(userId);
        if (wrapper == null || !(wrapper.get() instanceof Instant revokedAt)) {
            return false;
        }
        // 严格早于比较：撤销同一秒签发的凭证放行，撤销最迟 1 秒内生效
        return issuedAt.toInstant().truncatedTo(ChronoUnit.SECONDS).isBefore(revokedAt);
    }
}
