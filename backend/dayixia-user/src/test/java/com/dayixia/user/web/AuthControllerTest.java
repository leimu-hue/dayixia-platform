package com.dayixia.user.web;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.GlobalExceptionHandler;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.user.api.AuthService;
import com.dayixia.user.api.model.LoginSession;
import com.dayixia.user.api.model.UserProfileVO;
import com.dayixia.user.impl.security.request.TokenCookieWriter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Locale;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证接口的统一响应、Cookie 下发与错误映射测试（对应测试计划 2.8 正反用例）。
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private Locale originalLocale;

    private static final String CLIENT_IP = "127.0.0.1";

    @Mock
    private AuthService authService;
    @Mock
    private TokenCookieWriter tokenCookieWriter;

    private MockMvc mockMvc;

    private static LoginSession session() {
        return new LoginSession(new UserProfileVO(1L, "dayixia_001", "dayixia@example.com", "", "", "user"),
                "access-1", "refresh-1");
    }

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, tokenCookieWriter))
                .setControllerAdvice(new GlobalExceptionHandler(new MessageHelper(messageSource)))
                .build();
    }

    @Test
    void register_success_returnsProfileOnlyAndWritesCookies() throws Exception {
        when(authService.register(any(), eq(CLIENT_IP), isNull())).thenReturn(session());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dayixia_001\",\"email\":\"dayixia@example.com\",\"password\":\"abc12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value(""))
                .andExpect(jsonPath("$.data.user.username").value("dayixia_001"))
                // 令牌不进入响应体，只经 Set-Cookie 下发
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.tokenType").doesNotExist())
                .andExpect(jsonPath("$.data.expiresIn").doesNotExist());

        verify(tokenCookieWriter).writePair(any(HttpServletResponse.class), eq("access-1"), eq("refresh-1"));
    }

    @Test
    void register_invalidBody_returns400ParamInvalidWithFieldHint() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40001))
                .andExpect(jsonPath("$.msg").value(containsString("username")));
    }

    @Test
    void register_duplicateUsername_returns409WithErrorCode() throws Exception {
        when(authService.register(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.USERNAME_EXISTS));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dayixia_001\",\"email\":\"dayixia@example.com\",\"password\":\"abc12345\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901))
                .andExpect(jsonPath("$.msg").isNotEmpty());
    }

    @Test
    void login_success_writesCookies() throws Exception {
        when(authService.login(any(), eq(CLIENT_IP), isNull())).thenReturn(session());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"dayixia_001\",\"password\":\"abc12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.id").value(1))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist());

        verify(tokenCookieWriter).writePair(any(HttpServletResponse.class), eq("access-1"), eq("refresh-1"));
    }

    @Test
    void login_failed_returns401WithLoginFailedCode() throws Exception {
        when(authService.login(any(), any(), any())).thenThrow(new BusinessException(ErrorCode.LOGIN_FAILED));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"dayixia_001\",\"password\":\"wrong1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40103));
    }

    @Test
    void login_tooManyAttempts_returns429() throws Exception {
        when(authService.login(any(), any(), any()))
                .thenThrow(new BusinessException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"dayixia_001\",\"password\":\"wrong1234\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(42901))
                .andExpect(jsonPath("$.msg").isNotEmpty());
    }

    @Test
    void refresh_readsRefreshTokenFromCookieAndRewritesPair() throws Exception {
        when(authService.refresh(eq("refresh-1"), eq(CLIENT_IP), isNull())).thenReturn(session());

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie(TokenCookieWriter.REFRESH_COOKIE_NAME, "refresh-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.username").value("dayixia_001"));

        verify(tokenCookieWriter).writePair(any(HttpServletResponse.class), eq("access-1"), eq("refresh-1"));
    }

    @Test
    void refresh_invalidCredential_returns40106() throws Exception {
        when(authService.refresh(isNull(), any(), any()))
                .thenThrow(new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID));

        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40106))
                .andExpect(jsonPath("$.msg").isNotEmpty());
    }

    @Test
    void logout_revokesSessionAndClearsCookies() throws Exception {
        mockMvc.perform(post("/api/auth/logout").cookie(new Cookie(TokenCookieWriter.REFRESH_COOKIE_NAME, "refresh-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(authService).logout("refresh-1");
        verify(tokenCookieWriter).clearPair(any(), any(HttpServletResponse.class));
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }
}
