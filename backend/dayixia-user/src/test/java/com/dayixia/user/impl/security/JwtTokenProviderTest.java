package com.dayixia.user.impl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.config.AuthProperties;
import com.dayixia.user.impl.model.TokenDetail;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * 登录凭证签发与解析测试（对应测试计划 2.5）。
 */
class JwtTokenProviderTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";

    private final JwtTokenProvider tokenProvider = new JwtTokenProvider(new AuthProperties(SECRET, 7200L));

    @Test
    void generateThenParse_roundTripKeepsClaimsAndTokenIdentity() {
        String token = tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.ADMIN));

        TokenDetail detail = tokenProvider.parse(token);

        assertThat(detail.principal().id()).isEqualTo(1L);
        assertThat(detail.principal().username()).isEqualTo("dayixia_001");
        assertThat(detail.principal().role()).isEqualTo(Role.ADMIN);
        assertThat(detail.tokenId()).isNotBlank();
        assertThat(detail.issuedAt()).isNotNull();
    }

    @Test
    void generate_eachTokenCarriesDistinctTokenId() {
        UserPrincipal principal = new UserPrincipal(1L, "dayixia_001", Role.USER);

        TokenDetail first = tokenProvider.parse(tokenProvider.generate(principal));
        TokenDetail second = tokenProvider.parse(tokenProvider.generate(principal));

        assertThat(first.tokenId()).isNotEqualTo(second.tokenId());
    }

    @Test
    void parse_legacyTokenWithoutTokenId_compatible() {
        String legacy = Jwts.builder()
                .subject("1")
                .claim("username", "dayixia_001")
                .claim("role", "user")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        TokenDetail detail = tokenProvider.parse(legacy);

        assertThat(detail.principal().id()).isEqualTo(1L);
        assertThat(detail.tokenId()).isNull();
        assertThat(detail.issuedAt()).isNull();
    }

    @Test
    void parse_tamperedToken_treatedAsNotLoggedIn() {
        String token = tokenProvider.generate(new UserPrincipal(1L, "dayixia_001", Role.USER));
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
                .issuedAt(new Date(System.currentTimeMillis() - 10_000))
                .expiration(new Date(System.currentTimeMillis() - 5_000))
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
