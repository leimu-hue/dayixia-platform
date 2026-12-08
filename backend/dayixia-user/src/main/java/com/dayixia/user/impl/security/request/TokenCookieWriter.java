package com.dayixia.user.impl.security.request;

import com.dayixia.user.config.AuthProperties;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 令牌 Cookie 的统一写入与清理出口，避免各处自行拼装属性。
 *
 * <p>两枚令牌 Cookie 均为 HttpOnly + SameSite=Lax：访问令牌作用于站点根路径，
 * 刷新令牌路径限定在认证入口前缀，业务接口不会收到刷新令牌；跨站校验 Cookie 的清理
 * 交由 {@link CsrfTokenCookie}，保证同名同路径。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCookieWriter {

    /**
     * 访问令牌 Cookie 名。
     */
    public static final String ACCESS_COOKIE_NAME = "dx_access";

    /**
     * 刷新令牌 Cookie 名。
     */
    public static final String REFRESH_COOKIE_NAME = "dx_refresh";

    private static final String ACCESS_COOKIE_PATH = "/";

    /**
     * 刷新令牌只在认证入口携带，缩小暴露面。
     */
    private static final String REFRESH_COOKIE_PATH = "/api/auth";

    private static final String SAME_SITE_LAX = "Lax";

    private final AuthProperties authProperties;
    private final CsrfTokenCookie csrfTokenCookie;

    @PostConstruct
    void warnOnInsecureCookie() {
        if (!authProperties.cookieSecure()) {
            log.warn("Token cookies are issued without the Secure attribute "
                    + "(dayixia.auth.cookie-secure=false); enable it in production");
        }
    }

    /**
     * 写入访问令牌与刷新令牌 Cookie。
     *
     * @param response     响应对象
     * @param accessToken  访问令牌明文
     * @param refreshToken 刷新令牌明文
     */
    public void writePair(HttpServletResponse response, String accessToken, String refreshToken) {
        write(response, ACCESS_COOKIE_NAME, accessToken, ACCESS_COOKIE_PATH,
                authProperties.accessTokenExpireSeconds());
        write(response, REFRESH_COOKIE_NAME, refreshToken, REFRESH_COOKIE_PATH,
                authProperties.refreshTokenExpireSeconds());
    }

    /**
     * 清理两枚令牌 Cookie 与跨站校验 Cookie（登出）。
     *
     * @param request  请求对象（校验 Cookie 的清理按请求上下文定位）
     * @param response 响应对象
     */
    public void clearPair(HttpServletRequest request, HttpServletResponse response) {
        write(response, ACCESS_COOKIE_NAME, "", ACCESS_COOKIE_PATH, 0);
        write(response, REFRESH_COOKIE_NAME, "", REFRESH_COOKIE_PATH, 0);
        csrfTokenCookie.clear(request, response);
    }

    private void write(HttpServletResponse response, String name, String value, String path, long maxAgeSeconds) {
        // 用 ResponseCookie 拼 Set-Cookie 头以携带 SameSite；取值只有 JWT、Base64URL 与空串，无需额外编码
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .path(path)
                .httpOnly(true)
                .sameSite(SAME_SITE_LAX)
                .secure(authProperties.cookieSecure())
                .maxAge(maxAgeSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
