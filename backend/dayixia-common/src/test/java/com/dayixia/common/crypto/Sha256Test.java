package com.dayixia.common.crypto;

import org.junit.jupiter.api.Test;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * SHA-256 共享算法测试：已知结果、输出格式与分段构建一致性。
 */
class Sha256Test {

    private static final String ABC = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String EMPTY = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    @Test
    void hexOfKnownContent() {
        assertThat(Sha256.hex("abc")).isEqualTo(ABC);
        assertThat(Sha256.hex("abc".getBytes(UTF_8))).isEqualTo(ABC);
        assertThat(Sha256.hex("")).isEqualTo(EMPTY);
    }

    @Test
    void outputIsLowercaseHexOfFixedLength() {
        assertThat(Sha256.hex("hello")).hasSize(64).isEqualTo(Sha256.hex("hello"));
    }

    @Test
    void builderMatchesOneShot() {
        assertThat(Sha256.builder().update("ab").update("c".getBytes(UTF_8)).hex()).isEqualTo(ABC);
    }
}
