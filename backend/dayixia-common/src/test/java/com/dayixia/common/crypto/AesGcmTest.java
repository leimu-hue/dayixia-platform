package com.dayixia.common.crypto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AES-GCM 共享算法测试：往返、随机 IV、密文损坏与密钥不匹配。
 */
class AesGcmTest {

    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(UTF_8);
    private static final byte[] OTHER_KEY = "fedcba9876543210fedcba9876543210".getBytes(UTF_8);

    private AesGcm cipher;

    @BeforeEach
    void setUp() {
        cipher = new AesGcm(KEY);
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
    void tooShortCipherFails() {
        String shortCipher = Base64.getEncoder().encodeToString(new byte[10]);

        assertThatThrownBy(() -> cipher.decrypt(shortCipher))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongKeyFails() {
        String cipherText = cipher.encrypt("data");

        assertThatThrownBy(() -> new AesGcm(OTHER_KEY).decrypt(cipherText))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsStandardAesKeyLengths() {
        AesGcm aes128 = new AesGcm(new byte[16]);
        AesGcm aes192 = new AesGcm(new byte[24]);
        AesGcm aes256 = new AesGcm(new byte[32]);

        assertThat(aes128.decrypt(aes128.encrypt("data"))).isEqualTo("data");
        assertThat(aes192.decrypt(aes192.encrypt("data"))).isEqualTo("data");
        assertThat(aes256.decrypt(aes256.encrypt("data"))).isEqualTo("data");
    }

    @Test
    void invalidKeyLengthFails() {
        assertThatThrownBy(() -> new AesGcm(new byte[15]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AesGcm(new byte[31]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AesGcm(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
