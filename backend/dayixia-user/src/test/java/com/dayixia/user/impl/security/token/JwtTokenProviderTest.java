package com.dayixia.user.impl.security.token;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.config.AuthProperties;
import com.dayixia.user.domain.TokenDetail;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 登录凭证签发与解析测试（对应测试计划 2.5，含令牌治理 T2 / T4 增量）。
 */
class JwtTokenProviderTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";

    private static final long ACCESS_EXPIRE_SECONDS = 900L;

    private final JwtTokenProvider tokenProvider = new JwtTokenProvider(
            new AuthProperties(SECRET, ACCESS_EXPIRE_SECONDS, 2_592_000L, 5, false));

    private static Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    @Test
    void generateThenParse_roundTripKeepsClaimsAndTokenIdentity() {
        String token = tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.ADMIN), 0L);

        TokenDetail detail = tokenProvider.parse(token);

        assertThat(detail.principal().id()).isEqualTo(1L);
        assertThat(detail.principal().username()).isEqualTo("dayixia_001");
        assertThat(detail.principal().role()).isEqualTo(Role.ADMIN);
        assertThat(detail.tokenId()).isNotBlank();
        assertThat(detail.issuedAt()).isNotNull();
        assertThat(detail.authVersion()).isZero();
    }

    @Test
    void generate_carriesProvidedAuthVersion() {
        String token = tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.USER), 3L);

        Claims claims = parseClaims(token);
        TokenDetail detail = tokenProvider.parse(token);

        assertThat(claims.get("typ", String.class)).isEqualTo("access");
        assertThat(claims.get("authVersion", Long.class)).isEqualTo(3L);
        assertThat(detail.authVersion()).isEqualTo(3L);
    }

    @Test
    void generate_negativeVersion_isRejected() {
        assertThatThrownBy(() -> tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.USER), -1L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void generate_declaresAccessTokenType() {
        String token = tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.USER), 0L);

        Claims claims = parseClaims(token);

        assertThat(claims.get("typ", String.class)).isEqualTo("access");
    }

    @Test
    void generate_eachTokenCarriesDistinctTokenId() {
        UserPrincipal principal = new UserPrincipal(1L, "dayixia_001", Role.USER);

        TokenDetail first = tokenProvider.parse(tokenProvider.generate(principal, 0L));
        TokenDetail second = tokenProvider.parse(tokenProvider.generate(principal, 0L));

        assertThat(first.tokenId()).isNotEqualTo(second.tokenId());
    }

    @Test
    void parse_missingAuthVersionClaim_isRejected() {
        String token = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .claim("typ", "access")
                .id("jti")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_negativeAuthVersionClaim_isRejected() {
        String token = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .claim("typ", "access")
                .claim("authVersion", -1L)
                .id("jti")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_tokenWithoutTypeClaim_isRejected() {
        String token = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .id("jti")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_tokenWithoutIdClaim_isRejected() {
        String token = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .claim("typ", "access")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_tokenWithoutIssuedAtClaim_isRejected() {
        String token = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .claim("typ", "access")
                .id("jti")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(token))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_tokenWithOtherType_treatedAsNotLoggedIn() {
        String refreshLike = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .claim("typ", "refresh")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(refreshLike))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_expiredWithinClockSkew_accepted() {
        String recentlyExpired = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .claim("typ", "access")
                .claim("authVersion", 0L)
                .id("jti")
                .issuedAt(new Date(System.currentTimeMillis() - 60_000))
                .expiration(new Date(System.currentTimeMillis() - 30_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        TokenDetail detail = tokenProvider.parse(recentlyExpired);

        assertThat(detail.principal().id()).isEqualTo(1L);
    }

    @Test
    void parse_tamperedToken_treatedAsNotLoggedIn() {
        String token = tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.USER), 0L);
        String otherSecret = "another-secret-key-with-at-least-32-chars!";
        String tampered = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "admin")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(otherSecret.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThat(tampered).isNotEqualTo(token);
        assertThatThrownBy(() -> tokenProvider.parse(tampered))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }

    @Test
    void parse_expiredToken_treatedAsLoginExpired() {
        String expired = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .issuedAt(new Date(System.currentTimeMillis() - 300_000))
                .expiration(new Date(System.currentTimeMillis() - 120_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> tokenProvider.parse(expired))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.LOGIN_EXPIRED));
    }

    @Test
    void parse_malformedToken_treatedAsNotLoggedIn() {
        assertThatThrownBy(() -> tokenProvider.parse("not-a-jwt"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
        assertThatThrownBy(() -> tokenProvider.parse(""))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
    }
}
