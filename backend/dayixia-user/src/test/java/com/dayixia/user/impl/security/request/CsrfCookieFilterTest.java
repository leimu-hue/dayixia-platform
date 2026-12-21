package com.dayixia.user.impl.security.request;

import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.user.config.AuthProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import tools.jackson.databind.ObjectMapper;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 跨站请求伪造防护过滤测试（对应令牌治理 T6 配套防护）。
 */
class CsrfCookieFilterTest {

    private Locale originalLocale;

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";
    private static final String COOKIE_NAME = "XSRF-TOKEN";

    private final AtomicBoolean chainInvoked = new AtomicBoolean();

    private final FilterChain chain = (request, response) -> chainInvoked.set(true);

    private CsrfCookieFilter filter;

    private static MockHttpServletRequest request(String method, String uri, String cookieValue,
                                                  String headerValue) {
        MockServletContext servletContext = new MockServletContext();
        // 5.0 容器走 Set-Cookie 头下发校验值，便于断言
        servletContext.setMajorVersion(5);
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, method, uri);
        if (cookieValue != null) {
            request.setCookies(new Cookie(COOKIE_NAME, cookieValue));
        }
        if (headerValue != null) {
            request.addHeader(CsrfTokenCookie.HEADER_NAME, headerValue);
        }
        return request;
    }

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
        CsrfTokenCookie csrfTokenCookie =
                new CsrfTokenCookie(new AuthProperties(SECRET, 900L, 2_592_000L, 5, false));
        filter = new CsrfCookieFilter(csrfTokenCookie,
                new SecurityErrorWriter(new MessageHelper(messageSource), new ObjectMapper()));
        chainInvoked.set(false);
    }

    @Test
    void readRequest_withoutCsrf_passesAndIssuesCookie() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("GET", "/api/user/me", null, null), response, chain);

        assertThat(chainInvoked).isTrue();
        // 任何响应都保证携带一枚可用校验值，登录响应亦然
        assertThat(response.getHeader("Set-Cookie")).isNotNull();
    }

    @Test
    void writeRequest_withoutCsrfHeader_rejected() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("PUT", "/api/user/me", "token-1", null), response, chain);

        assertThat(chainInvoked).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("\"code\":40301");
    }

    @Test
    void writeRequest_withMismatchedCsrfHeader_rejected() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("POST", "/api/user/avatar", "token-1", "token-2"), response, chain);

        assertThat(chainInvoked).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void writeRequest_withMatchingCsrfHeader_passes() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpServletRequest request = request("PUT", "/api/user/me", "token-1", "token-1");

        filter.doFilter(request, response, chain);

        assertThat(chainInvoked).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void authEntryPost_exemptFromCsrf() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("POST", "/api/auth/login", null, null), response, chain);

        assertThat(chainInvoked).isTrue();
    }

    @Test
    void logout_isNotExempt_requiresCsrfHeader() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("POST", "/api/auth/logout", "token-1", null), response, chain);

        // 登出匿名可访问但不豁免校验，避免第三方页面跨站触发被动登出
        assertThat(chainInvoked).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void logout_withCsrfHeader_passes() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("POST", "/api/auth/logout", "token-1", "token-1"), response, chain);

        assertThat(chainInvoked).isTrue();
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }
}
