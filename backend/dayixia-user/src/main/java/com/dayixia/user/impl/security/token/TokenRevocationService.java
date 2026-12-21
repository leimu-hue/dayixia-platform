package com.dayixia.user.impl.security.token;

import com.dayixia.cache.CacheNames;
import com.dayixia.user.mapper.UserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 登录凭证撤销登记与判定（撤销机制唯一出入口）。
 *
 * <p>两级撤销：凭证级黑名单仅失效单个凭证（登出）；用户级撤销通过原子递增账号令牌版本
 * 失效该用户此前签发的全部凭证（改密码、禁用账号）。判定先查凭证级黑名单，再按主键读取账号
 * 当前版本与令牌携带版本比较，不依赖实例本地时间。
 */
@Slf4j
@Component
public class TokenRevocationService {

    private final Cache tokenRevokedCache;
    private final UserMapper userMapper;

    public TokenRevocationService(CacheManager cacheManager, UserMapper userMapper) {
        Cache tokenRevoked = cacheManager.getCache(CacheNames.AUTH_TOKEN_REVOKED);
        if (tokenRevoked == null) {
            throw new IllegalStateException("Token revocation cache must be registered: "
                    + CacheNames.AUTH_TOKEN_REVOKED);
        }
        this.tokenRevokedCache = tokenRevoked;
        this.userMapper = userMapper;
    }

    /**
     * 凭证级撤销：仅失效指定凭证（登出）。
     *
     * @param tokenId 凭证唯一标识
     */
    public void revokeToken(String tokenId) {
        tokenRevokedCache.put(tokenId, Boolean.TRUE);
        log.info("Token revoked tokenId={}", tokenId);
    }

    /**
     * 用户级撤销：原子递增账号令牌版本，失效该用户此前签发的全部凭证（改密码、禁用账号）。
     *
     * @param userId     目标用户 ID；为空时无操作
     * @param operatorId 发起操作人 ID，无登录态时传 0
     */
    public void revokeUser(Long userId, Long operatorId) {
        if (userId == null) {
            return;
        }
        Long auditOperatorId = operatorId == null ? 0L : operatorId;
        int updated = userMapper.incrementAuthVersion(userId, auditOperatorId, LocalDateTime.now());
        log.info("User token version incremented userId={} operatorId={} updated={}",
                userId, auditOperatorId, updated);
    }

    /**
     * 撤销判定：凭证级黑名单优先，其次比较账号当前令牌版本与令牌携带版本。
     *
     * @param userId         用户 ID
     * @param tokenId        凭证唯一标识
     * @param tokenAuthVersion 令牌携带的账号令牌版本
     * @return true 表示已撤销，须拒绝
     */
    public boolean isRevoked(Long userId, String tokenId, Long tokenAuthVersion) {
        if (userId == null || tokenId == null || tokenId.isBlank() || tokenAuthVersion == null) {
            throw new IllegalArgumentException("userId, tokenId and tokenAuthVersion are required");
        }
        if (tokenAuthVersion < 0) {
            throw new IllegalArgumentException("tokenAuthVersion must not be negative");
        }
        if (tokenRevokedCache.get(tokenId) != null) {
            return true;
        }
        Long currentVersion = userMapper.selectAuthVersionById(userId);
        if (currentVersion == null) {
            return true;
        }
        return !currentVersion.equals(tokenAuthVersion);
    }
}
