package com.dayixia.user.api.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

/**
 * 账号审核状态。
 *
 * <p>库值固定为 0-禁用、1-正常、2-待审核、3-已驳回；只描述账号生命周期，
 * 不复用公共启用状态枚举。库中读写经 {@code @EnumValue} 映射，业务代码不出现字面量。
 */
public enum UserStatus {

    /**
     * 禁用。
     */
    DISABLED(0),
    /**
     * 正常。
     */
    NORMAL(1),
    /**
     * 待审核。
     */
    PENDING(2),
    /**
     * 已驳回。
     */
    REJECTED(3);

    @EnumValue
    private final int code;

    UserStatus(int code) {
        this.code = code;
    }

    /**
     * 按库值解析账号状态。
     *
     * @param code 库值，可为 null
     * @return 对应状态；null 或未知取值返回 null
     */
    public static UserStatus ofCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (UserStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }

    /**
     * 按库值解析账号状态，未识别取值按参数非法抛出。
     *
     * @param code  库值，可为 null
     * @param field 出参字段名，用于构造参数非法提示
     * @return 对应状态；入参为 null 返回 null
     * @throws BusinessException 取值不在枚举范围
     */
    public static UserStatus ofCodeOrThrow(Integer code, String field) {
        if (code == null) {
            return null;
        }
        UserStatus status = ofCode(code);
        if (status == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, field);
        }
        return status;
    }

    public int code() {
        return code;
    }
}
