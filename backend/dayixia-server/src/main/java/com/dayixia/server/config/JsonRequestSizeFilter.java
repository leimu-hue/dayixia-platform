package com.dayixia.server.config;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;
import com.dayixia.common.i18n.MessageHelper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 应用层请求体防线：对已知长度的 JSON 请求，在进入容器与解析器前按 Content-Length 拒绝过大请求；
 * 未知长度请求由 Jackson 解析约束兜底。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class JsonRequestSizeFilter extends OncePerRequestFilter {

    /**
     * JSON 原始请求体上限（字节），与 Jackson max-document-length 保持一致。
     */
    static final long MAX_JSON_BODY_BYTES = 256 * 1024;

    private final MessageHelper messageHelper;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        long contentLength = request.getContentLengthLong();
        if (contentLength > MAX_JSON_BODY_BYTES && isJson(request)) {
            log.warn("Reject oversized JSON request path={} contentLength={} max={}",
                    request.getRequestURI(), contentLength, MAX_JSON_BODY_BYTES);
            writeContentTooLong(response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isJson(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null || contentType.isBlank()) {
            return false;
        }
        try {
            return MediaType.parseMediaType(contentType).isCompatibleWith(MediaType.APPLICATION_JSON);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void writeContentTooLong(HttpServletResponse response) throws IOException {
        ErrorCode errorCode = ErrorCode.MSG_CONTENT_TOO_LONG;
        String message = messageHelper.get(errorCode);
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(errorCode, message)));
    }
}
