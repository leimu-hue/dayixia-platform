package com.dayixia.user.api.model;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 注册请求。
 *
 * <p>用户名 3–32 位字母/数字/下划线；邮箱标准格式且不超过 128 字符；
 * 密码 8–64 位且至少包含字母与数字。
 */
public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 32) @Pattern(regexp = "[A-Za-z0-9_]+") String username,
        @NotBlank @Size(max = 128) String email,
        @NotBlank @Size(min = 8, max = 64) String password) {

    private static final String EMAIL_PATTERN = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+";

    public RegisterRequest {
        if (username == null || !username.matches("[A-Za-z0-9_]{3,32}")) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "username");
        }
        if (email == null || email.length() > 128 || !email.matches(EMAIL_PATTERN)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "email");
        }
        if (!validPassword(password)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "password");
        }
    }

    /**
     * 密码规则：8–64 位且至少包含一个字母与一个数字。
     */
    static boolean validPassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 64) {
            return false;
        }
        return password.matches(".*[A-Za-z].*") && password.matches(".*[0-9].*");
    }
}
