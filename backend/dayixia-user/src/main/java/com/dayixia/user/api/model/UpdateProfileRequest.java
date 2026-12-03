package com.dayixia.user.api.model;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改个人资料请求。
 *
 * <p>昵称 1–32 字符；头像 URL 不超过 255 字符，空串表示清空。
 */
public record UpdateProfileRequest(
        @NotBlank @Size(min = 1, max = 32) String nickname,
        @NotBlank @Size(max = 255) String avatar) {

    public UpdateProfileRequest {
        if (nickname == null || nickname.isBlank() || nickname.length() > 32) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "nickname");
        }
        if (avatar == null || avatar.length() > 255) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "avatar");
        }
    }
}
