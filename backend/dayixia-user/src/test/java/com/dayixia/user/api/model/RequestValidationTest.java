package com.dayixia.user.api.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

/**
 * 请求对象边界校验测试（对应测试计划第四章边界条件）。
 */
class RequestValidationTest {

    @Test
    void username_lengthAndCharsetBoundary() {
        assertThatCode(() -> new RegisterRequest("abc", "dayixia@example.com", "abc12345")).doesNotThrowAnyException();
        assertThatCode(() -> new RegisterRequest("a".repeat(32), "dayixia@example.com", "abc12345"))
                .doesNotThrowAnyException();

        assertParamInvalid(() -> new RegisterRequest("ab", "dayixia@example.com", "abc12345"));
        assertParamInvalid(() -> new RegisterRequest("a".repeat(33), "dayixia@example.com", "abc12345"));
        assertParamInvalid(() -> new RegisterRequest("bad-name!", "dayixia@example.com", "abc12345"));
    }

    @Test
    void password_lengthAndContentBoundary() {
        assertThatCode(() -> new RegisterRequest("dayixia_001", "dayixia@example.com", "abcd1234"))
                .doesNotThrowAnyException();
        assertThatCode(() -> new RegisterRequest("dayixia_001", "dayixia@example.com", "a1".repeat(32)))
                .doesNotThrowAnyException();

        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "dayixia@example.com", "abc1234"));
        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "dayixia@example.com", "a1".repeat(32) + "x"));
        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "dayixia@example.com", "abcdefgh"));
        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "dayixia@example.com", "12345678"));
    }

    @Test
    void email_formatAndLengthBoundary() {
        assertThatCode(() -> new RegisterRequest("dayixia_001", "a".repeat(116) + "@example.com", "abc12345"))
                .doesNotThrowAnyException();

        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "dayixiaexample.com", "abc12345"));
        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "dayixia@", "abc12345"));
        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "a".repeat(117) + "@example.com", "abc12345"));
        assertParamInvalid(() -> new RegisterRequest("dayixia_001", "", "abc12345"));
    }

    @Test
    void nickname_lengthBoundary() {
        assertThatCode(() -> new UpdateProfileRequest("小", "")).doesNotThrowAnyException();
        assertThatCode(() -> new UpdateProfileRequest("a".repeat(32), "")).doesNotThrowAnyException();

        assertParamInvalid(() -> new UpdateProfileRequest("", ""));
        assertParamInvalid(() -> new UpdateProfileRequest("a".repeat(33), ""));
    }

    @Test
    void avatar_lengthBoundary() {
        assertThatCode(() -> new UpdateProfileRequest("小搭", "a".repeat(255))).doesNotThrowAnyException();

        assertParamInvalid(() -> new UpdateProfileRequest("小搭", "a".repeat(256)));
        assertParamInvalid(() -> new UpdateProfileRequest("小搭", null));
    }

    @Test
    void avatar_blankPassesBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validate(new UpdateProfileRequest("小搭", ""))).isEmpty();
        assertThat(validator.validate(new UpdateProfileRequest("小搭", "a".repeat(255)))).isEmpty();
    }

    @Test
    void loginRequest_requiresAccountAndPassword() {
        assertThatCode(() -> new LoginRequest("dayixia_001", "abc12345")).doesNotThrowAnyException();

        assertParamInvalid(() -> new LoginRequest("", "abc12345"));
        assertParamInvalid(() -> new LoginRequest("dayixia_001", " "));
    }

    @Test
    void changePasswordRequest_requiresOldAndValidNewPassword() {
        assertThatCode(() -> new ChangePasswordRequest("abc12345", "xyz67890")).doesNotThrowAnyException();

        assertParamInvalid(() -> new ChangePasswordRequest("", "xyz67890"));
        assertParamInvalid(() -> new ChangePasswordRequest("abc12345", "xyz6789"));
    }

    @Test
    void userStatusRequest_requiresStatus() {
        assertThat(new UserStatusRequest(1).status()).isEqualTo(1);
        assertParamInvalid(() -> new UserStatusRequest(null));
    }

    private void assertParamInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable executable) {
        assertThatThrownBy(executable)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }
}
