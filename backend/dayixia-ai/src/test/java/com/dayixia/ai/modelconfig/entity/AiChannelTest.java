package com.dayixia.ai.modelconfig.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.dayixia.common.enums.EnabledStatus;

/**
 * 通道实体派生判断测试：密钥配置只看密文是否非空，启用状态只看状态值。
 */
class AiChannelTest {

    @Test
    void isApiKeyConfigured_cipherPresent_returnsTrue() {
        assertThat(channel("cipher").isApiKeyConfigured()).isTrue();
    }

    @Test
    void isApiKeyConfigured_cipherMissing_returnsFalse() {
        assertThat(channel(null).isApiKeyConfigured()).isFalse();
        assertThat(channel("").isApiKeyConfigured()).isFalse();
        assertThat(channel("   ").isApiKeyConfigured()).isFalse();
    }

    @Test
    void isEnabled_statusEnabled_returnsTrue() {
        assertThat(channelWithStatus(EnabledStatus.ENABLED).isEnabled()).isTrue();
    }

    @Test
    void isEnabled_statusDisabledOrMissing_returnsFalse() {
        assertThat(channelWithStatus(EnabledStatus.DISABLED).isEnabled()).isFalse();
        assertThat(channelWithStatus(null).isEnabled()).isFalse();
    }

    private AiChannel channel(String cipher) {
        AiChannel channel = new AiChannel();
        channel.setApiKeyCipher(cipher);
        return channel;
    }

    private AiChannel channelWithStatus(EnabledStatus status) {
        AiChannel channel = new AiChannel();
        channel.setStatus(status);
        return channel;
    }
}
