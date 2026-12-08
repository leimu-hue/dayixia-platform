package com.dayixia.user.impl.security.request;

import com.dayixia.user.config.AuthProperties;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 跨站校验 Cookie 的下发、比对与清理测试（对应令牌治理 T6 配套防护）。
 */
class CsrfTokenCookieTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";

    private final CsrfTokenCookie csrfTokenCookie =
            new CsrfTokenCookie(new AuthProperties(SECRET, 900L, 2_592_000L, 5, false));

    private static MockHttpServletRequest requestWith(String cookieValue, String headerValue) {
        MockServletContext servletContext = new MockServletContext();
        // 5.0 容器走 Set-Cookie 头下发（含 SameSite），便于断言完整属性
        servletContext.setMajorVersion(5);
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        if (cookieValue != null) {
            request.setCookies(new Cookie(CsrfTokenCookie.COOKIE_NAME, cookieValue));
        }
        if (headerValue != null) {
            request.addHeader(CsrfTokenCookie.HEADER_NAME, headerValue);
        }
        return request;
    }

    /**
     * 取响应里下发的校验 Cookie 头：不同 Servlet 版本分别走 Cookie 与 Set-Cookie 头
     */
    private static String issuedCookie(MockHttpServletResponse response) {
        return response.getHeader("Set-Cookie");
    }

    @Test
    void ensure_missingValue_issuesCookie() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        csrfTokenCookie.ensure(requestWith(null, null), response);

        assertThat(issuedCookie(response))
                .startsWith(CsrfTokenCookie.COOKIE_NAME + "=")
                .doesNotContain(CsrfTokenCookie.COOKIE_NAME + "=;")
                .contains("Path=/")
                .contains("SameSite=Lax")
                .doesNotContain("HttpOnly");
    }

    @Test
    void ensure_existingValue_keptAsIs() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        csrfTokenCookie.ensure(requestWith("existing-token", null), response);

        assertThat(issuedCookie(response)).isNull();
    }

    @Test
    void matches_headerEqualsCookie() {
        assertThat(csrfTokenCookie.matches(requestWith("token-1", "token-1"))).isTrue();
    }

    @Test
    void matches_headerMissing_rejected() {
        assertThat(csrfTokenCookie.matches(requestWith("token-1", null))).isFalse();
    }

    @Test
    void matches_cookieMissing_rejected() {
        assertThat(csrfTokenCookie.matches(requestWith(null, "token-1"))).isFalse();
    }

    @Test
    void matches_differentValues_rejected() {
        assertThat(csrfTokenCookie.matches(requestWith("token-1", "token-2"))).isFalse();
    }

    @Test
    void clear_expiresCookie() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        csrfTokenCookie.clear(requestWith("token-1", null), response);

        assertThat(issuedCookie(response))
                .startsWith(CsrfTokenCookie.COOKIE_NAME + "=;")
                .contains("Max-Age=0");
    }
}
