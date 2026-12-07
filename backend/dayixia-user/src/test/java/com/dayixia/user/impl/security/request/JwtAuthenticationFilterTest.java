package com.dayixia.user.impl.security.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.enums.Role;
import com.dayixia.user.api.model.UserPrincipal;
import com.dayixia.user.impl.security.token.JwtTokenProvider;
import com.dayixia.user.impl.security.token.TokenDetail;
import com.dayixia.user.impl.security.token.TokenRevocationService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;

/**
 * 令牌解析过滤器行为测试：Cookie 优先、请求头兜底、撤销拦截与登录态建立（对应测试计划 2.6）。
 */
@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final Date ISSUED_AT = new Date(1_700_000_000_000L);
    private static final UserPrincipal PRINCIPAL = new UserPrincipal(1L, "dayixia_001", Role.USER);
    private static final TokenDetail DETAIL = new TokenDetail(PRINCIPAL, "jti-1", ISSUED_AT);

    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private TokenRevocationService tokenRevocationService;

    private JwtAuthenticationFilter filter;

    private final AtomicReference<Authentication> captured = new AtomicReference<>();

    /** 过滤链内捕获登录态：过滤器在请求结束后强制清理安全上下文。 */
    private final FilterChain capturingChain = (request, response) ->
            captured.set(SecurityContextHolder.getContext().getAuthentication());

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(tokenProvider, tokenRevocationService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, JwtAuthenticationFilter.BEARER_PREFIX + token);
        return request;
    }

    private MockHttpServletRequest requestWithCookie(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(TokenCookieWriter.ACCESS_COOKIE_NAME, token));
        return request;
    }

    @Test
    void resolveAuthentication_validToken_establishesAuthenticationWithTokenDetail() throws Exception {
        when(tokenProvider.parse("good")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", ISSUED_AT)).thenReturn(false);

        filter.doFilter(requestWithToken("good"), new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getPrincipal()).isSameAs(PRINCIPAL);
        assertThat(captured.get().getDetails()).isSameAs(DETAIL);
    }

    @Test
    void resolveAuthentication_cookieToken_establishesAuthentication() throws Exception {
        when(tokenProvider.parse("cookie-token")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", ISSUED_AT)).thenReturn(false);

        filter.doFilter(requestWithCookie("cookie-token"), new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getPrincipal()).isSameAs(PRINCIPAL);
    }

    @Test
    void resolveAuthentication_cookiePreferredOverHeader() throws Exception {
        when(tokenProvider.parse("cookie-token")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", ISSUED_AT)).thenReturn(false);
        MockHttpServletRequest request = requestWithToken("header-token");
        request.setCookies(new Cookie(TokenCookieWriter.ACCESS_COOKIE_NAME, "cookie-token"));

        filter.doFilter(request, new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNotNull();
        verify(tokenProvider).parse("cookie-token");
    }

    @Test
    void resolveAuthentication_emptyCookieFallsBackToHeader() throws Exception {
        when(tokenProvider.parse("header-token")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", ISSUED_AT)).thenReturn(false);
        MockHttpServletRequest request = requestWithToken("header-token");
        request.setCookies(new Cookie(TokenCookieWriter.ACCESS_COOKIE_NAME, ""));

        filter.doFilter(request, new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNotNull();
        verify(tokenProvider).parse("header-token");
    }

    @Test
    void resolveAuthentication_revokedToken_doesNotEstablishAuthentication() throws Exception {
        when(tokenProvider.parse("revoked")).thenReturn(DETAIL);
        when(tokenRevocationService.isRevoked(1L, "jti-1", ISSUED_AT)).thenReturn(true);

        filter.doFilter(requestWithToken("revoked"), new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNull();
    }

    @Test
    void resolveAuthentication_parseFailure_doesNotEstablishAuthentication() throws Exception {
        when(tokenProvider.parse("bad")).thenThrow(new BusinessException(ErrorCode.NOT_LOGGED_IN));

        filter.doFilter(requestWithToken("bad"), new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNull();
    }

    @Test
    void resolveAuthentication_missingCredential_skipsParsing() throws Exception {
        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNull();
        verifyNoInteractions(tokenProvider);
    }

    @Test
    void resolveAuthentication_legacyToken_revocationCheckedWithNullTokenId() throws Exception {
        TokenDetail legacy = new TokenDetail(PRINCIPAL, null, null);
        when(tokenProvider.parse("legacy")).thenReturn(legacy);
        when(tokenRevocationService.isRevoked(1L, null, null)).thenReturn(false);

        filter.doFilter(requestWithToken("legacy"), new MockHttpServletResponse(), capturingChain);

        assertThat(captured.get()).isNotNull();
        verify(tokenRevocationService).isRevoked(1L, null, null);
    }
}
