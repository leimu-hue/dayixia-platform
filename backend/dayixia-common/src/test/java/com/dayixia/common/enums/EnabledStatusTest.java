package com.dayixia.common.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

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
}
