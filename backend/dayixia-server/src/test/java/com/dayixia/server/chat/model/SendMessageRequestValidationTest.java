package com.dayixia.server.chat.model;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 发送消息请求体 Bean Validation 边界测试。
 */
class SendMessageRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void contentByteLimitBoundary() {
        assertThat(violations(new SendMessageRequest("a".repeat(32_768), null))).isEmpty();
        assertThat(violations(new SendMessageRequest("a".repeat(32_769), null))).isNotEmpty();
    }

    @Test
    void contentMultibyteByteLimitBoundary() {
        String exact = "你".repeat(10_922) + "ab";
        assertThat(violations(new SendMessageRequest(exact, null))).isEmpty();
        assertThat(violations(new SendMessageRequest(exact + "a", null))).isNotEmpty();
    }

    @Test
    void contentLeadingAndTrailingWhitespaceNotCounted() {
        String body = " ".repeat(40_000) + "hi" + " ".repeat(40_000);

        assertThat(violations(new SendMessageRequest(body, null))).isEmpty();
    }

    @Test
    void blankContentAndOverlongClientMessageIdRejected() {
        assertThat(violations(new SendMessageRequest("   ", null))).isNotEmpty();
        assertThat(violations(new SendMessageRequest("hi", "x".repeat(65)))).isNotEmpty();
        assertThat(violations(new SendMessageRequest("hi", "x".repeat(64)))).isEmpty();
    }

    private Set<ConstraintViolation<SendMessageRequest>> violations(SendMessageRequest request) {
        return validator.validate(request);
    }
}
