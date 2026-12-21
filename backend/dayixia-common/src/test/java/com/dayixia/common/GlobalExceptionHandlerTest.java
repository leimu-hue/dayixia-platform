package com.dayixia.common;

import com.dayixia.common.i18n.MessageHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 全局异常处理器测试：参数类异常不向客户端暴露框架原始消息。
 */
class GlobalExceptionHandlerTest {

    private Locale originalLocale;

    private GlobalExceptionHandler handler;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.ENGLISH);
        handler = new GlobalExceptionHandler(new MessageHelper(messageSource));
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(handler)
                .build();
    }

    @Test
    void malformedParameter_returnsGenericMessageWithoutParameterName() throws Exception {
        mockMvc.perform(get("/test/malformed").param("count", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.msg", not(containsString("count"))))
                .andExpect(jsonPath("$.msg", not(containsString("abc"))));
    }

    @Test
    void methodValidation_returnsGenericMessageWithoutFrameworkDetail() {
        HandlerMethodValidationException exception = mock(HandlerMethodValidationException.class);
        when(exception.getAllErrors()).thenReturn(List.of());
        when(exception.getMessage()).thenReturn("internal method signature detail");

        ResponseEntity<Result<Void>> response = handler.handleMethodValidation(exception, Locale.ENGLISH);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.PARAM_INVALID.getCode());
        assertThat(response.getBody().msg()).doesNotContain("internal method signature detail");
    }

    @RestController
    static class TestController {

        @GetMapping("/test/malformed")
        String malformed(@RequestParam("count") int count) {
            return String.valueOf(count);
        }
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }
}
