package com.dayixia.common.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 是否标记枚举的库值映射测试。
 */
class YesNoTest {

    @Test
    void code_matchesDatabaseValues() {
        assertThat(YesNo.YES.code()).isEqualTo(1);
        assertThat(YesNo.NO.code()).isZero();
    }

    @Test
    void ofCode_roundTripsEveryValue() {
        for (YesNo flag : YesNo.values()) {
            assertThat(YesNo.ofCode(flag.code())).isSameAs(flag);
        }
    }

    @Test
    void ofCode_nullOrUnknown_returnsNull() {
        assertThat(YesNo.ofCode(null)).isNull();
        assertThat(YesNo.ofCode(2)).isNull();
    }

    @Test
    void isYes_onlyForYes() {
        assertThat(YesNo.YES.isYes()).isTrue();
        assertThat(YesNo.NO.isYes()).isFalse();
    }
}
