package com.dayixia.ai.support.crypto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 共享加解密测试（对应测试计划 2.3）。
 */
class SecretCipherTest {

    private static final String SECRET =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final String OTHER_SECRET =
            Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

    private SecretCipher cipher;

    @BeforeEach
    void setUp() {
        cipher = new SecretCipher(new SecretCipherProperties(SECRET));
    }

    @Test
    void encryptDecryptRoundTrip() {
        assertThat(cipher.decrypt(cipher.encrypt("channel-credential"))).isEqualTo("channel-credential");
    }

    @Test
    void samePlainTextProducesDifferentCipherText() {
        String first = cipher.encrypt("same");
        String second = cipher.encrypt("same");

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo(cipher.decrypt(second));
    }

    @Test
    void blankPlainTextReturnsEmpty() {
        assertThat(cipher.encrypt("")).isEmpty();
        assertThat(cipher.encrypt("  ")).isEmpty();
        assertThat(cipher.encrypt(null)).isEmpty();
    }

    @Test
    void tamperedCipherFails() {
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt("data"));
        raw[raw.length - 1] ^= 0x01;

        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(raw)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongMasterKeyFails() {
        String cipherText = cipher.encrypt("data");
        SecretCipher other = new SecretCipher(new SecretCipherProperties(OTHER_SECRET));

        assertThatThrownBy(() -> other.decrypt(cipherText))
                .isInstanceOf(IllegalStateException.class);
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
