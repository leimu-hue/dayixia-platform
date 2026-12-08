package com.dayixia.server.support;

import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Arrays;
import java.util.Optional;

/**
 * 登录态封装：屏蔽令牌载体差异（Cookie 或请求头），验证主题只依赖 {@link #authorize()} 与 {@link #token()}。
 *
 * <p>当前认证形态把两枚令牌写入 HttpOnly Cookie，跨站校验采用双提交式（校验 Cookie + 同名请求头），
 * 因此本类同时承载校验值：写请求需带 Cookie 与 {@code X-XSRF-TOKEN} 请求头。
 * 令牌载体变更时只改本类一处，验证主题不受影响。
 *
 * @param account     登录使用的账号标识
 * @param cookies     登录响应下发的全部 Cookie（含令牌与跨站校验值）
 * @param csrfToken   跨站校验值，取不到时为 null
 * @param accessToken 访问令牌明文，供 {@link #token()} 返回
 */
public record LoginSession(String account, Cookie[] cookies, String csrfToken, String accessToken) {

    /**
     * 访问令牌 Cookie 名，与 TokenCookieWriter.ACCESS_COOKIE_NAME 保持一致。
     */
    private static final String ACCESS_COOKIE_NAME = "dx_access";

    /**
     * 跨站校验 Cookie 名，与 CsrfTokenCookie.COOKIE_NAME 保持一致。
     */
    private static final String CSRF_COOKIE_NAME = "XSRF-TOKEN";

    /**
     * 跨站校验请求头名，与 CsrfTokenCookie.HEADER_NAME 保持一致。
     */
    private static final String CSRF_HEADER_NAME = "X-XSRF-TOKEN";

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * 从认证响应中提取登录态。
     *
     * @param account  登录使用的账号标识
     * @param response 注册 / 登录 / 续期的响应
     * @return 登录态
     * @throws IllegalStateException 响应未下发访问令牌 Cookie
     */
    public static LoginSession of(String account, MockHttpServletResponse response) {
        Cookie[] cookies = response.getCookies();
        String accessToken = cookieValue(cookies, ACCESS_COOKIE_NAME)
                .orElseThrow(() -> new IllegalStateException(
                        "Auth response did not set the access token cookie " + ACCESS_COOKIE_NAME));
        String csrfToken = cookieValue(cookies, CSRF_COOKIE_NAME).orElse(null);
        return new LoginSession(account, cookies.clone(), csrfToken, accessToken);
    }

    private static Optional<String> cookieValue(Cookie[] cookies, String name) {
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isEmpty())
                .findFirst();
    }

    /**
     * 为请求注入登录态：Cookie、授权头与跨站校验头。
     *
     * @return MockMvc 请求后处理器
     */
    public RequestPostProcessor authorize() {
        return request -> {
            request.setCookies(cookies.clone());
            request.addHeader(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + accessToken);
            if (csrfToken != null) {
                request.addHeader(CSRF_HEADER_NAME, csrfToken);
            }
            return request;
        };
    }

    /**
     * 访问令牌明文。
     *
     * @return 访问令牌
     */
    public String token() {
        return accessToken;
    }
}
