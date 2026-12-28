package com.dayixia.user.api.enums;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserStatusTest {

    @Test
    void codesMatchApiContract() {
        assertThat(UserStatus.DISABLED.code()).isZero();
        assertThat(UserStatus.NORMAL.code()).isEqualTo(1);
        assertThat(UserStatus.PENDING.code()).isEqualTo(2);
        assertThat(UserStatus.REJECTED.code()).isEqualTo(3);
    }

    @Test
    void ofCode_roundTripsKnownCodesAndRejectsUnknown() {
        for (UserStatus status : UserStatus.values()) {
            assertThat(UserStatus.ofCode(status.code())).isSameAs(status);
        }
        assertThat(UserStatus.ofCode(null)).isNull();
        assertThat(UserStatus.ofCode(4)).isNull();
        assertThat(UserStatus.ofCode(-1)).isNull();
    }

    @Test
    void ofCodeOrThrow_returnsNullForNullAndThrowsForUnknown() {
        assertThat(UserStatus.ofCodeOrThrow(null, "status")).isNull();
        assertThat(UserStatus.ofCodeOrThrow(2, "status")).isSameAs(UserStatus.PENDING);
        assertThatThrownBy(() -> UserStatus.ofCodeOrThrow(9, "status"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }
}
