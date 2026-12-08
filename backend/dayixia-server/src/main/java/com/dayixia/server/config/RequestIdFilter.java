package com.dayixia.server.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 请求标识：为每个请求确定 X-Request-Id，写入日志上下文并在响应头回传，便于串联同一次请求的全部日志。
 *
 * <p>客户端（网关或前端）可自带标识，仅接受 8–64 位字母、数字、下划线、短横线；不合法即丢弃重新生成，
 * 不向调用方报错。线程池复用场景下必须在 {@code finally} 清理日志上下文，否则后续请求会串用上一个标识。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    /**
     * 请求与响应共用的头名。
     */
    public static final String HEADER_NAME = "X-Request-Id";

    /**
     * 日志上下文键，与日志输出格式中的 {@code %X{requestId}} 对应。
     */
    public static final String MDC_KEY = "requestId";

    private static final Pattern ACCEPTED = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    /**
     * 沿用合法标识，否则生成 32 位无连字符 UUID（落在允许的长度区间内）。
     */
    static String resolve(String candidate) {
        if (candidate != null && ACCEPTED.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String requestId = resolve(request.getHeader(HEADER_NAME));
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER_NAME, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
