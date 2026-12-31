package com.dayixia.user.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 管理端审核驳回请求。
 *
 * @param reason 驳回原因，去除首尾空白后 1–200 字
 */
public record UserRejectRequest(
        @NotBlank @Size(max = 200) String reason) {

    public UserRejectRequest {
        reason = reason == null ? null : reason.strip();
    }
}
