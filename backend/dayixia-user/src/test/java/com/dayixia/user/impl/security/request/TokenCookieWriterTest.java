package com.dayixia.user.impl.security.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.dayixia.user.config.AuthProperties;

/**
 * 令牌 Cookie 属性与清理测试（对应令牌治理 T6）。
 */
class TokenCookieWriterTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";

    private static AuthProperties properties(boolean cookieSecure) {
        return new AuthProperties(SECRET, 900L, 2_592_000L, 5, cookieSecure);
    }

    @Test
    void writePair_setsHttpOnlyCookiesWithConfiguredLifetime() {
        CsrfTokenCookie csrfTokenCookie = mock(CsrfTokenCookie.class);
        TokenCookieWriter writer = new TokenCookieWriter(properties(false), csrfTokenCookie);
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writePair(response, "access-token", "refresh-token");

        List<String> cookies = response.getHeaders("Set-Cookie");
        assertThat(cookies).hasSize(2);
        assertThat(cookies.get(0))
                .startsWith(TokenCookieWriter.ACCESS_COOKIE_NAME + "=access-token")
                .contains("Path=/")
                .contains("Max-Age=900")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .doesNotContain("Secure");
        assertThat(cookies.get(1))
                .startsWith(TokenCookieWriter.REFRESH_COOKIE_NAME + "=refresh-token")
                .contains("Path=/api/auth")
                .contains("Max-Age=2592000")
                .contains("HttpOnly")
                .contains("SameSite=Lax");
    }

    @Test
    void writePair_secureEnabled_addsSecureAttribute() {
        CsrfTokenCookie csrfTokenCookie = mock(CsrfTokenCookie.class);
        TokenCookieWriter writer = new TokenCookieWriter(properties(true), csrfTokenCookie);
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.writePair(response, "access-token", "refresh-token");

        assertThat(response.getHeaders("Set-Cookie")).allSatisfy(cookie -> assertThat(cookie).contains("Secure"));
    }

    @Test
    void clearPair_expiresBothTokenCookiesAndCsrfValue() {
        CsrfTokenCookie csrfTokenCookie = mock(CsrfTokenCookie.class);
        TokenCookieWriter writer = new TokenCookieWriter(properties(false), csrfTokenCookie);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.clearPair(request, response);

        List<String> cookies = response.getHeaders("Set-Cookie");
        assertThat(cookies).hasSize(2);
        assertThat(cookies.get(0))
                .startsWith(TokenCookieWriter.ACCESS_COOKIE_NAME + "=")
                .contains("Path=/")
                .contains("Max-Age=0");
        assertThat(cookies.get(1))
                .startsWith(TokenCookieWriter.REFRESH_COOKIE_NAME + "=")
                .contains("Path=/api/auth")
                .contains("Max-Age=0");
        // 跨站校验 Cookie 的清理与下发共用同一出口，保证同名同路径
        verify(csrfTokenCookie).clear(request, response);
    }
}
