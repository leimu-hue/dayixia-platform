package com.dayixia.user.impl.security.request;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.Result;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

/**
 * 过滤链 403 / 401 的统一 JSON 输出，跨站校验与路径级鉴权共用一个出口。
 */
@Component
@RequiredArgsConstructor
public class SecurityErrorWriter {

    private final MessageSource messageSource;
    private final ObjectMapper objectMapper;

    /**
     * 按错误码写出统一响应结构。
     *
     * @param response  响应对象
     * @param errorCode 错误码（决定 HTTP 状态）
     * @throws IOException 写出失败
     */
    public void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        String message = messageSource.getMessage(errorCode.name(), null, errorCode.name(),
                LocaleContextHolder.getLocale());
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(errorCode, message)));
    }
}
