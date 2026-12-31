package com.dayixia.user.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 修改个人资料请求。
 *
 * <p>昵称 1–32 字符；头像资源 ID 为 null 时不修改，0 时清空。
 */
public record UpdateProfileRequest(
        @NotBlank @Size(min = 1, max = 32) String nickname,
        @PositiveOrZero Long avatarResourceId) {
}
