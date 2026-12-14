package com.dayixia.common.enums;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 启用状态枚举的库值映射测试。
 */
class EnabledStatusTest {

    @Test
    void code_matchesDatabaseValues() {
        assertThat(EnabledStatus.ENABLED.code()).isEqualTo(1);
        assertThat(EnabledStatus.DISABLED.code()).isZero();
    }

    @Test
    void ofCode_roundTripsEveryValue() {
        for (EnabledStatus status : EnabledStatus.values()) {
            assertThat(EnabledStatus.ofCode(status.code())).isSameAs(status);
        }
    }

    @Test
    void ofCode_nullOrUnknown_returnsNull() {
        assertThat(EnabledStatus.ofCode(null)).isNull();
        assertThat(EnabledStatus.ofCode(2)).isNull();
        assertThat(EnabledStatus.ofCode(-1)).isNull();
    }

    @Test
    void isEnabled_onlyForEnabled() {
        assertThat(EnabledStatus.ENABLED.isEnabled()).isTrue();
        assertThat(EnabledStatus.DISABLED.isEnabled()).isFalse();
    }

    @Test
    void ofCodeOrThrow_keepsNullAndUnknownSemantics() {
        assertThat(EnabledStatus.ofCodeOrThrow(null, "status")).isNull();
        assertThat(EnabledStatus.ofCodeOrThrow(1, "status")).isSameAs(EnabledStatus.ENABLED);
        assertThat(EnabledStatus.ofCodeOrThrow(0, "status")).isSameAs(EnabledStatus.DISABLED);
    }

    @Test
    void ofCodeOrThrow_unknownValueIsParamInvalid() {
        assertThatThrownBy(() -> EnabledStatus.ofCodeOrThrow(2, "status"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));
    }
}
