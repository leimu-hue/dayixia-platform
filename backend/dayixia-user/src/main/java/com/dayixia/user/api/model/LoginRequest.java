package com.dayixia.user.api.model;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 登录请求。
 *
 * <p>account 为登录标识：用户名或邮箱，统一入口识别。
 */
public record LoginRequest(
        @NotBlank @Size(max = 128) String account,
        @NotBlank @Size(max = 64) String password) {

    public LoginRequest {
        if (account == null || account.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "account");
        }
        if (password == null || password.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "password");
        }
    }
}
