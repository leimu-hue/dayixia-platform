package com.dayixia.common.claim;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 持有者凭证统一授予结果。
 *
 * @param token          本次授予的随机凭证，36 位小写连字符 UUID
 * @param grantedAt      截断到秒的授予时间
 * @param leaseExpiresAt 按领域租约时长计算的秒级租约到期时间
 */
public record ClaimGrant(String token, LocalDateTime grantedAt, LocalDateTime leaseExpiresAt) {

    public ClaimGrant {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("claim token must not be blank");
        }
        Objects.requireNonNull(grantedAt, "grantedAt");
        Objects.requireNonNull(leaseExpiresAt, "leaseExpiresAt");
    }
}
