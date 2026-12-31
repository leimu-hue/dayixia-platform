package com.dayixia.user.api.model;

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
        @NotBlank @Size(max = 128) @Pattern(regexp = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+") String email,
        @NotBlank @Size(min = 8, max = 64)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9])[\\s\\S]{8,64}$") String password) {
}
