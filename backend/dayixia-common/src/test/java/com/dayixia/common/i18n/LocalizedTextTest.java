package com.dayixia.common.i18n;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地化文本值对象测试。
 */
class LocalizedTextTest {

    @Test
    void ofKeepsMessageKeyAndSupportsValueEquality() {
        LocalizedText text = LocalizedText.of(MessageKeys.CHANNEL_TYPE_PLATFORM);

        assertThat(text.key()).isEqualTo(MessageKeys.CHANNEL_TYPE_PLATFORM);
        assertThat(text).isEqualTo(new LocalizedText(MessageKeys.CHANNEL_TYPE_PLATFORM));
        assertThat(text).isNotEqualTo(LocalizedText.of(MessageKeys.CHANNEL_TYPE_QQ));
    }

    @Test
    void rejectsBlankKey() {
        assertThatThrownBy(() -> LocalizedText.of(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LocalizedText.of("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
