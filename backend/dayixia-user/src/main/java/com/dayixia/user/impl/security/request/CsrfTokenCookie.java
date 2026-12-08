package com.dayixia.user.impl.security.request;

import com.dayixia.user.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * 跨站校验 Cookie（双提交式）：服务端下发校验值，写请求必须回传同名请求头。
 *
 * <p>Cookie 对页面脚本可读（只承载校验值，不是凭据）；已有校验值时保持原值不变，
 * 保证同一浏览器内取值稳定，写请求的请求头与 Cookie 不会因响应并发而错配。
 */
@Component
public class CsrfTokenCookie {

    /**
     * 校验 Cookie 名。
     */
    public static final String COOKIE_NAME = "XSRF-TOKEN";

    /**
     * 校验请求头名。
     */
    public static final String HEADER_NAME = "X-XSRF-TOKEN";

    private static final String COOKIE_PATH = "/";

    private static final String SAME_SITE_LAX = "Lax";

    private final CookieCsrfTokenRepository repository;

    public CsrfTokenCookie(AuthProperties authProperties) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookiePath(COOKIE_PATH);
        repository.setCookieCustomizer(builder -> builder
                .sameSite(SAME_SITE_LAX)
                .secure(authProperties.cookieSecure()));
        this.repository = repository;
    }

    /**
     * 缺少校验值时补发一枚；已有值原样保留。
     *
     * @param request  请求对象
     * @param response 响应对象
     */
    public void ensure(HttpServletRequest request, HttpServletResponse response) {
        if (repository.loadToken(request) != null) {
            return;
        }
        repository.saveToken(repository.generateToken(request), request, response);
    }

    /**
     * 写请求校验：Cookie 中的校验值必须与请求头一致。
     *
     * @param request 请求对象
     * @return true 表示校验通过
     */
    public boolean matches(HttpServletRequest request) {
        CsrfToken expected = repository.loadToken(request);
        String actual = request.getHeader(HEADER_NAME);
        if (expected == null || actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getToken().getBytes(UTF_8), actual.getBytes(UTF_8));
    }

    /**
     * 清除校验值（登出）。
     *
     * @param request  请求对象
     * @param response 响应对象
     */
    public void clear(HttpServletRequest request, HttpServletResponse response) {
        repository.saveToken(null, request, response);
    }
}
