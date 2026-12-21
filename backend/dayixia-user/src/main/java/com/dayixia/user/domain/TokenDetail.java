package com.dayixia.user.domain;

import com.dayixia.user.api.model.UserPrincipal;

import java.util.Date;
import java.util.Objects;

/**
 * 凭证细节模型：登录态 + 凭证唯一标识 + 签发时间 + 账号令牌版本。
 */
public record TokenDetail(UserPrincipal principal, String tokenId, Date issuedAt, Long authVersion) {

    public TokenDetail {
        Objects.requireNonNull(principal, "principal");
        if (tokenId == null || tokenId.isBlank()) {
            throw new IllegalArgumentException("tokenId must not be blank");
        }
        Objects.requireNonNull(issuedAt, "issuedAt");
        Objects.requireNonNull(authVersion, "authVersion");
        if (authVersion < 0) {
            throw new IllegalArgumentException("authVersion must not be negative");
        }
    }
}
