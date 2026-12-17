package com.dayixia.ai.channel.support;

import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.LocalizedText;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 渠道凭证编解码测试（对应测试计划 2.2）。
 */
class ChannelCredentialCodecTest {

    private final ChannelTypeCatalog catalog = new ChannelTypeCatalog();
    private ChannelCredentialCodec codec;

    @BeforeEach
    void setUp() {
        codec = new ChannelCredentialCodec(JsonMapper.builder().build());
    }

    @Test
    void normalizeSortsKeysAndKeepsValues() {
        Map<String, String> credential = new HashMap<>();
        credential.put("token", "t");
        credential.put("appId", "id");
        credential.put("appSecret", "secret");

        String json = codec.normalize(credential, qq());

        assertThat(json).isEqualTo("{\"appId\":\"id\",\"appSecret\":\"secret\",\"token\":\"t\"}");
    }

    @Test
    void missingRequiredFieldIsRejected() {
        assertThatThrownBy(() -> codec.normalize(Map.of("appId", "id"), qq()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_CREDENTIAL_INVALID));
    }

    @Test
    void unknownFieldIsRejected() {
        assertThatThrownBy(() -> codec.normalize(Map.of("appId", "id", "appSecret", "s", "foo", "x"), qq()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void blankValueIsRejected() {
        assertThatThrownBy(() -> codec.normalize(Map.of("appId", "", "appSecret", "s"), qq()))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalize(Map.of("appId", "  ", "appSecret", "s"), qq()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void tooLongValueIsRejected() {
        String tooLong = "x".repeat(129);

        assertThatThrownBy(() -> codec.normalize(Map.of("appId", tooLong, "appSecret", "s"), qq()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void optionalTypeAllowsEmptyCredential() {
        ChannelTypeDescriptor platform = catalog.find("PLATFORM").orElseThrow();

        assertThat(codec.normalize(null, platform)).isEmpty();
        assertThat(codec.normalize(Map.of(), platform)).isEmpty();
    }

    @Test
    void requiredTypeRejectsEmptyCredential() {
        assertThatThrownBy(() -> codec.normalize(Map.of(), qq()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_CREDENTIAL_INVALID));
    }

    @Test
    void serializedSizeOverLimitIsRejected() {
        ChannelTypeDescriptor freeForm = new ChannelTypeDescriptor(
                "CUSTOM", LocalizedText.of("channel.type.custom"),
                false, true, false, "^[A-Za-z0-9_.:-]{1,128}$", List.of());
        Map<String, String> credential = new HashMap<>();
        for (int i = 0; i < 16; i++) {
            credential.put("field" + i, "x".repeat(600));
        }

        assertThatThrownBy(() -> codec.normalize(credential, freeForm))
                .isInstanceOf(BusinessException.class);
    }

    private ChannelTypeDescriptor qq() {
        return catalog.find("QQ").orElseThrow();
    }
}
