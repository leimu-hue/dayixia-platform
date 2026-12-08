package com.dayixia.user.impl.security.request;

import com.dayixia.common.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * 跨站请求伪造防护：双提交式校验，写请求必须回传与校验 Cookie 同值的请求头。
 *
 * <p>校验值在每次响应上补齐（缺则补发、有则沿用），故登录响应也携带校验 Cookie。
 * 只有「匿名访问且首次调用时必然没有校验值」的三个认证入口豁免校验；登出不豁免，
 * 避免第三方页面能跨站触发用户被动登出（登出仍匿名可访问，前端已统一携带校验头）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CsrfCookieFilter extends OncePerRequestFilter {

    /**
     * 跨站校验豁免的认证入口：首次登录时浏览器尚无校验值，无法回传请求头。
     *
     * <p>该集合同时被安全配置用作匿名放行路径，两处共用避免新增入口时漏改一处。
     */
    public static final List<String> CSRF_EXEMPT_PATHS =
            List.of("/api/auth/register", "/api/auth/login", "/api/auth/refresh");

    /**
     * 安全方法不改变状态，无需校验。
     */
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "TRACE", "OPTIONS");

    private final CsrfTokenCookie csrfTokenCookie;
    private final SecurityErrorWriter securityErrorWriter;

    private static boolean requiresValidation(HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return false;
        }
        return !CSRF_EXEMPT_PATHS.contains(servletPath(request));
    }

    /**
     * 取站点内路径（去掉 contextPath），保证前缀/等值判断在非根部署下同样成立。
     */
    private static String servletPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath == null || contextPath.isEmpty()) {
            return uri;
        }
        return uri.substring(contextPath.length());
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {
        csrfTokenCookie.ensure(request, response);
        if (requiresValidation(request) && !csrfTokenCookie.matches(request)) {
            log.warn("CSRF validation failed method={} path={}", request.getMethod(), request.getRequestURI());
            securityErrorWriter.write(response, ErrorCode.NO_PERMISSION);
            return;
        }
        chain.doFilter(request, response);
    }
}
