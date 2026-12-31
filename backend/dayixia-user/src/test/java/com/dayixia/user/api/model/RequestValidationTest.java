package com.dayixia.user.api.model;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 请求对象 Bean Validation 边界测试（对应测试计划第四章边界条件）。
 */
class RequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void username_lengthAndCharsetBoundary() {
        assertThat(violations(new RegisterRequest("abc", "dayixia@example.com", "abc12345"))).isEmpty();
        assertThat(violations(new RegisterRequest("a".repeat(32), "dayixia@example.com", "abc12345"))).isEmpty();

        assertThat(violations(new RegisterRequest("ab", "dayixia@example.com", "abc12345"))).isNotEmpty();
        assertThat(violations(new RegisterRequest("a".repeat(33), "dayixia@example.com", "abc12345"))).isNotEmpty();
        assertThat(violations(new RegisterRequest("bad-name!", "dayixia@example.com", "abc12345"))).isNotEmpty();
    }

    @Test
    void password_lengthAndContentBoundary() {
        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@example.com", "abcd1234"))).isEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@example.com", "a1".repeat(32)))).isEmpty();

        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@example.com", "abc1234"))).isNotEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@example.com", "a1".repeat(32) + "x")))
                .isNotEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@example.com", "abcdefgh"))).isNotEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@example.com", "12345678"))).isNotEmpty();
    }

    @Test
    void email_formatAndLengthBoundary() {
        assertThat(violations(new RegisterRequest("dayixia_001", "a".repeat(116) + "@example.com", "abc12345")))
                .isEmpty();

        assertThat(violations(new RegisterRequest("dayixia_001", "dayixiaexample.com", "abc12345"))).isNotEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "dayixia@", "abc12345"))).isNotEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "a".repeat(117) + "@example.com", "abc12345")))
                .isNotEmpty();
        assertThat(violations(new RegisterRequest("dayixia_001", "", "abc12345"))).isNotEmpty();
    }

    @Test
    void nickname_lengthBoundary() {
        assertThat(violations(new UpdateProfileRequest("小", null))).isEmpty();
        assertThat(violations(new UpdateProfileRequest("a".repeat(32), null))).isEmpty();

        assertThat(violations(new UpdateProfileRequest("", null))).isNotEmpty();
        assertThat(violations(new UpdateProfileRequest("a".repeat(33), null))).isNotEmpty();
    }

    @Test
    void avatarResourceId_supportsUnchangedClearedAndPositiveValues() {
        assertThat(violations(new UpdateProfileRequest("小搭", null))).isEmpty();
        assertThat(violations(new UpdateProfileRequest("小搭", 0L))).isEmpty();
        assertThat(violations(new UpdateProfileRequest("小搭", 42L))).isEmpty();

        assertThat(violations(new UpdateProfileRequest("小搭", -1L))).isNotEmpty();
    }

    @Test
    void loginRequest_requiresAccountAndPassword() {
        assertThat(violations(new LoginRequest("dayixia_001", "abc12345"))).isEmpty();

        assertThat(violations(new LoginRequest("", "abc12345"))).isNotEmpty();
        assertThat(violations(new LoginRequest("dayixia_001", " "))).isNotEmpty();
    }

    @Test
    void changePasswordRequest_requiresOldAndValidNewPassword() {
        assertThat(violations(new ChangePasswordRequest("abc12345", "xyz67890"))).isEmpty();

        assertThat(violations(new ChangePasswordRequest("", "xyz67890"))).isNotEmpty();
        assertThat(violations(new ChangePasswordRequest("abc12345", "xyz6789"))).isNotEmpty();
    }

    @Test
    void userStatusRequest_requiresStatus() {
        assertThat(new UserStatusRequest(1).status()).isEqualTo(1);
        assertThat(violations(new UserStatusRequest(1))).isEmpty();
        assertThat(violations(new UserStatusRequest(null))).isNotEmpty();
    }

    @Test
    void userRejectRequest_trimsAndValidatesReasonLength() {
        assertThat(new UserRejectRequest("  资料不完整  ").reason()).isEqualTo("资料不完整");
        assertThat(violations(new UserRejectRequest("原因"))).isEmpty();
        assertThat(violations(new UserRejectRequest("x".repeat(200)))).isEmpty();

        assertThat(violations(new UserRejectRequest(null))).isNotEmpty();
        assertThat(violations(new UserRejectRequest(""))).isNotEmpty();
        assertThat(violations(new UserRejectRequest("   "))).isNotEmpty();
        assertThat(violations(new UserRejectRequest("x".repeat(201)))).isNotEmpty();
    }

    private Set<ConstraintViolation<Object>> violations(Object request) {
        return validator.validate(request);
    }
}
