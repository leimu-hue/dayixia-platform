package com.dayixia.user.impl.security.token;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.config.AuthProperties;
import com.dayixia.user.domain.TokenDetail;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * 登录凭证（JWT）签发与解析，认证体系中唯一的自研胶水层。
 *
 * <p>载荷：用户 ID、用户名、角色快照、唯一标识、类型声明、签发时间、过期时间与账号令牌版本；
 * HS256 对称签名。解析允许 60 秒时钟漂移；缺少必要声明或版本非法的凭证按未登录拒绝。
 */
@Component
public class JwtTokenProvider {

    /**
     * 访问令牌类型声明值。
     */
    static final String TOKEN_TYPE_ACCESS = "access";
    /**
     * 令牌校验允许的时钟偏移（秒）。
     */
    static final long CLOCK_SKEW_SECONDS = 60L;
    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TOKEN_TYPE = "typ";
    private static final String CLAIM_AUTH_VERSION = "authVersion";
    private final SecretKey secretKey;
    private final long expireSeconds;

    public JwtTokenProvider(AuthProperties authProperties) {
        this.secretKey = Keys.hmacShaKeyFor(authProperties.jwtSecret().getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = authProperties.accessTokenExpireSeconds();
    }

    /**
     * 签发访问令牌（含随机唯一标识与账号令牌版本）。
     *
     * @param principal   登录态模型（用户 ID、用户名、角色）
     * @param authVersion 账号当前令牌版本
     * @return 签名后的令牌字符串
     */
    public String generate(UserPrincipal principal, long authVersion) {
        if (authVersion < 0) {
            throw new IllegalArgumentException("authVersion must not be negative");
        }
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(principal.id()))
                .claim(CLAIM_USERNAME, principal.username())
                .claim(CLAIM_ROLE, principal.role().code())
                .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_ACCESS)
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireSeconds * 1000))
                .claim(CLAIM_AUTH_VERSION, authVersion)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析访问令牌。
     *
     * @param token 令牌字符串
     * @return 含登录态、唯一标识、签发时间与账号令牌版本的凭证细节
     * @throws BusinessException 令牌无效（未登录）或令牌过期（登录已过期）
     */
    public TokenDetail parse(String token) {
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .clockSkewSeconds(CLOCK_SKEW_SECONDS)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.LOGIN_EXPIRED, e);
        } catch (JwtException | IllegalArgumentException e) {
            // 篡改、格式非法统一按未登录处理，不透出内部细节
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN, e);
        }
        String tokenType;
        String tokenId;
        Date issuedAt;
        long authVersion;
        try {
            tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
            tokenId = claims.getId();
            issuedAt = claims.getIssuedAt();
            Object rawAuthVersion = claims.get(CLAIM_AUTH_VERSION);
            if (!(rawAuthVersion instanceof Integer) && !(rawAuthVersion instanceof Long)) {
                throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
            }
            authVersion = ((Number) rawAuthVersion).longValue();
        } catch (BusinessException e) {
            throw e;
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN, e);
        }
        if (!TOKEN_TYPE_ACCESS.equals(tokenType) || tokenId == null || tokenId.isBlank() || issuedAt == null
                || authVersion < 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        return new TokenDetail(toPrincipal(claims), tokenId, issuedAt, authVersion);
    }

    private UserPrincipal toPrincipal(Claims claims) {
        String subject = claims.getSubject();
        String username = claims.get(CLAIM_USERNAME, String.class);
        String role = claims.get(CLAIM_ROLE, String.class);
        if (subject == null || username == null || role == null) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        try {
            return new UserPrincipal(Long.valueOf(subject), username, Role.ofCode(role));
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN, e);
        }
    }
}
