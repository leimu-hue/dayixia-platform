package com.dayixia.user.api.model;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改密码请求。
 *
 * <p>新密码 8–64 位且至少包含一个字母与一个数字。
 */
public record ChangePasswordRequest(
        @NotBlank @Size(max = 64) String oldPassword,
        @NotBlank @Size(min = 8, max = 64) String newPassword) {

    public ChangePasswordRequest {
        if (oldPassword == null || oldPassword.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "oldPassword");
        }
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 64
                || !newPassword.matches(".*[A-Za-z].*") || !newPassword.matches(".*[0-9].*")) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "newPassword");
        }
    }
}
