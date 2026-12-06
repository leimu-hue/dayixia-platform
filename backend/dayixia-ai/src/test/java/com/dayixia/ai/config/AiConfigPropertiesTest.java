package com.dayixia.ai.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

/**
 * 主密钥配置绑定与启动期校验测试（对应测试计划 TC-129 ~ TC-131）。
 */
class AiConfigPropertiesTest {

    private static final String VALID_SECRET =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    @Test
    void validSecretIsAccepted() {
        assertThatCode(() -> new AiConfigProperties(VALID_SECRET)).doesNotThrowAnyException();
    }

    @Test
    void missingSecretFailsWithConfigKeyHint() {
        assertThatThrownBy(() -> new AiConfigProperties(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dayixia.ai.config-secret");
        assertThatThrownBy(() -> new AiConfigProperties("  "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dayixia.ai.config-secret");
    }

    @Test
    void invalidBase64Fails() {
        assertThatThrownBy(() -> new AiConfigProperties("not-base64!!"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }

    @Test
    void wrongSecretLengthFails() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> new AiConfigProperties(shortSecret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
