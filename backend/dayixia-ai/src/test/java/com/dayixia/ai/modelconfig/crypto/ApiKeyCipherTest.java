package com.dayixia.ai.modelconfig.crypto;

import com.dayixia.ai.support.crypto.SecretCipher;
import com.dayixia.ai.support.crypto.SecretCipherProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * API Key 加解密与脱敏测试（对应测试计划 2.4）。
 */
class ApiKeyCipherTest {

    private static final String SECRET =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final String OTHER_SECRET =
            Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

    private ApiKeyCipher cipher;

    @BeforeEach
    void setUp() {
        cipher = new ApiKeyCipher(new SecretCipher(new SecretCipherProperties(SECRET)));
    }

    @Test
    void encryptAndDecryptRoundTrip() {
        String plainKey = "sk-abcdef1234563f9a";

        assertThat(cipher.decrypt(cipher.encrypt(plainKey))).isEqualTo(plainKey);
    }

    @Test
    void samePlainKeyProducesDifferentCipherText() {
        String first = cipher.encrypt("sk-abcdef1234563f9a");
        String second = cipher.encrypt("sk-abcdef1234563f9a");

        assertThat(first).isNotEqualTo(second);
        assertThat(cipher.decrypt(first)).isEqualTo(cipher.decrypt(second));
    }

    @Test
    void maskKeepsLastFourCharactersOnly() {
        String cipherText = cipher.encrypt("sk-abcdef1234563f9a");

        String masked = cipher.mask(cipherText);

        assertThat(masked).isEqualTo("****3f9a");
    }

    @Test
    void maskBlankCipherReturnsEmpty() {
        assertThat(cipher.mask("")).isEmpty();
        assertThat(cipher.mask(null)).isEmpty();
    }

    @Test
    void maskShortPlainKeyReturnsStarsOnly() {
        assertThat(cipher.mask(cipher.encrypt("abc"))).isEqualTo("****");
        assertThat(cipher.mask(cipher.encrypt("abcd"))).isEqualTo("****");
    }

    @Test
    void decryptTamperedCipherFails() {
        byte[] raw = Base64.getDecoder().decode(cipher.encrypt("sk-abcdef1234563f9a"));
        raw[raw.length - 1] ^= 0x01;

        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(raw)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void decryptTooShortCipherFails() {
        String shortCipher = Base64.getEncoder().encodeToString(new byte[10]);

        assertThatThrownBy(() -> cipher.decrypt(shortCipher))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void decryptWithWrongMasterKeyFails() {
        String cipherText = cipher.encrypt("sk-abcdef1234563f9a");
        ApiKeyCipher other = new ApiKeyCipher(new SecretCipher(new SecretCipherProperties(OTHER_SECRET)));

        assertThatThrownBy(() -> other.decrypt(cipherText))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void specialCharactersSurviveRoundTrip() {
        String plainKey = "sk-+/=中文密钥-测试";

        assertThat(cipher.decrypt(cipher.encrypt(plainKey))).isEqualTo(plainKey);
    }
}
