package com.dayixia.user.config;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.domain.TokenDetail;
import com.dayixia.user.impl.security.request.CsrfCookieFilter;
import com.dayixia.user.impl.security.request.JwtAuthenticationFilter;
import com.dayixia.user.impl.security.request.SecurityErrorWriter;
import com.dayixia.user.impl.security.request.TokenCookieWriter;
import com.dayixia.user.impl.security.token.JwtTokenProvider;
import com.dayixia.user.impl.security.token.TokenRevocationService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 过滤链 401 口径解析测试：未登录 / 登录已过期 / 登录已失效区分（对应测试计划 2.8）。
 */
class SecurityConfigTest {

    private static final TokenDetail DETAIL =
            new TokenDetail(new UserPrincipal(1L, "dayixia_001", Role.USER), "jti-1",
                    new Date(1_700_000_000_000L), 0L);

    private final JwtTokenProvider tokenProvider = mock(JwtTokenProvider.class);
    private final TokenRevocationService tokenRevocationService = mock(TokenRevocationService.class);

    // 过滤器与错误输出组件不参与 401 口径解析；跨源白名单取默认空值（同源部署）
    private final SecurityConfig securityConfig = new SecurityConfig(
            mock(JwtAuthenticationFilter.class), mock(CsrfCookieFilter.class), tokenProvider,
            tokenRevocationService, mock(SecurityErrorWriter.class), new CorsProperties(null));

    private static MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, JwtAuthenticationFilter.BEARER_PREFIX + token);
        return request;
    }

    private static MockHttpServletRequest requestWithCookieToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(TokenCookieWriter.ACCESS_COOKIE_NAME, token));
        return request;
    }

    @Test
    void resolveUnauthorizedCode_missingToken_returnsNotLoggedIn() {
        ErrorCode code = securityConfig.resolveUnauthorizedCode(new MockHttpServletRequest());

        assertThat(code).isEqualTo(ErrorCode.NOT_LOGGED_IN);
    }

    @Test
    void resolveUnauthorizedCode_expiredToken_returnsLoginExpired() {
        when(tokenProvider.parse("expired")).thenThrow(new BusinessException(ErrorCode.LOGIN_EXPIRED));

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithToken("expired"));

        assertThat(code).isEqualTo(ErrorCode.LOGIN_EXPIRED);
    }

    @Test
    void resolveUnauthorizedCode_invalidToken_returnsNotLoggedIn() {
        when(tokenProvider.parse("bad")).thenThrow(new BusinessException(ErrorCode.NOT_LOGGED_IN));

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithToken("bad"));

        assertThat(code).isEqualTo(ErrorCode.NOT_LOGGED_IN);
    }

    @Test
    void resolveUnauthorizedCode_revokedToken_returnsTokenRevoked() {
        when(tokenProvider.parse("revoked")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", DETAIL.authVersion())).thenReturn(true);

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithToken("revoked"));

        assertThat(code).isEqualTo(ErrorCode.TOKEN_REVOKED);
        assertThat(code.getCode()).isEqualTo(40105);
        assertThat(code.getHttpStatus().value()).isEqualTo(401);
    }

    @Test
    void resolveUnauthorizedCode_cookieToken_resolvedBeforeHeader() {
        when(tokenProvider.parse("cookie-token")).thenThrow(new BusinessException(ErrorCode.LOGIN_EXPIRED));

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithCookieToken("cookie-token"));

        assertThat(code).isEqualTo(ErrorCode.LOGIN_EXPIRED);
    }

    @Test
    void resolveUnauthorizedCode_validToken_returnsNotLoggedIn() {
        when(tokenProvider.parse("good")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", DETAIL.authVersion())).thenReturn(false);

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithToken("good"));

        assertThat(code).isEqualTo(ErrorCode.NOT_LOGGED_IN);
    }
}
