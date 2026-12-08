package com.dayixia.user.api.model;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import jakarta.validation.constraints.NotNull;

/**
 * 管理端账号状态变更请求。
 *
 * <p>status 仅允许 0（禁用）或 1（正常），取值合法性由服务层校验。
 */
public record UserStatusRequest(@NotNull Integer status) {

    public UserStatusRequest {
        if (status == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "status");
        }
    }
}
