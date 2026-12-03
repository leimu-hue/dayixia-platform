package com.dayixia.user.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.GlobalExceptionHandler;
import com.dayixia.user.api.AuthService;
import com.dayixia.user.api.model.LoginResultVO;
import com.dayixia.user.api.model.UserProfileVO;

/**
 * 认证接口的统一响应与错误映射测试（对应测试计划 2.8 正反用例）。
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler(messageSource))
                .build();
    }

    @Test
    void register_success_returnsUnifiedResponse() throws Exception {
        when(authService.register(any())).thenReturn(new LoginResultVO("token-1", "Bearer", 7200L,
                new UserProfileVO(1L, "dayixia_001", "dayixia@example.com", "", "", "user")));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dayixia_001\",\"email\":\"dayixia@example.com\",\"password\":\"abc12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.msg").value(""))
                .andExpect(jsonPath("$.data.accessToken").value("token-1"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").value(7200))
                .andExpect(jsonPath("$.data.user.username").value("dayixia_001"));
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
        when(authService.register(any())).thenThrow(new BusinessException(ErrorCode.USERNAME_EXISTS));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"dayixia_001\",\"email\":\"dayixia@example.com\",\"password\":\"abc12345\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901))
                .andExpect(jsonPath("$.msg").isNotEmpty());
    }

    @Test
    void login_failed_returns401WithLoginFailedCode() throws Exception {
        when(authService.login(any())).thenThrow(new BusinessException(ErrorCode.LOGIN_FAILED));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"dayixia_001\",\"password\":\"wrong1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40103));
    }
}
