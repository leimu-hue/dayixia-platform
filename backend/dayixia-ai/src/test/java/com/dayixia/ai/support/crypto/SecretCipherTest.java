package com.dayixia.ai.support.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 共享加解密装配测试：主密钥校验与算法委托。
 */
class SecretCipherTest {

    private static final String SECRET =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void encryptDecryptRoundTrip() {
        SecretCipher cipher = new SecretCipher(new SecretCipherProperties(SECRET));

        assertThat(cipher.decrypt(cipher.encrypt("channel-credential"))).isEqualTo("channel-credential");
    }

    @Test
    void missingOrShortMasterKeyFailsAtStartup() {
        assertThatThrownBy(() -> new SecretCipherProperties(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dayixia.ai.config-secret");
        assertThatThrownBy(() -> new SecretCipherProperties(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
