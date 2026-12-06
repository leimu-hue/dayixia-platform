package com.dayixia.user.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.impl.model.TokenDetail;
import com.dayixia.user.impl.security.JwtAuthenticationFilter;
import com.dayixia.user.impl.security.JwtTokenProvider;
import com.dayixia.user.impl.security.TokenRevocationService;

/**
 * 过滤链 401 口径解析测试：未登录 / 登录已过期 / 登录已失效区分（对应测试计划 2.8）。
 */
class SecurityConfigTest {

    private static final TokenDetail DETAIL =
            new TokenDetail(new UserPrincipal(1L, "dayixia_001", Role.USER), "jti-1", null);

    private final JwtTokenProvider tokenProvider = mock(JwtTokenProvider.class);
    private final TokenRevocationService tokenRevocationService = mock(TokenRevocationService.class);

    // 消息与序列化组件不参与 401 口径解析
    private final SecurityConfig securityConfig =
            new SecurityConfig(mock(JwtAuthenticationFilter.class), tokenProvider, tokenRevocationService, null, null);

    private static MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, JwtAuthenticationFilter.BEARER_PREFIX + token);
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
        when(tokenRevocationService.isRevoked(1L, "jti-1", null)).thenReturn(true);

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithToken("revoked"));

        assertThat(code).isEqualTo(ErrorCode.TOKEN_REVOKED);
        assertThat(code.getCode()).isEqualTo(40105);
        assertThat(code.getHttpStatus().value()).isEqualTo(401);
    }

    @Test
    void resolveUnauthorizedCode_validToken_returnsNotLoggedIn() {
        when(tokenProvider.parse("good")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", null)).thenReturn(false);

        ErrorCode code = securityConfig.resolveUnauthorizedCode(requestWithToken("good"));

        assertThat(code).isEqualTo(ErrorCode.NOT_LOGGED_IN);
    }
}
