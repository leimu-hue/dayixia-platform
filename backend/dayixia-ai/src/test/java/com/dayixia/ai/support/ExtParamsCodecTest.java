package com.dayixia.ai.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 扩展参数编解码测试：各领域共用形状规则，保留键按领域区分。
 */
class ExtParamsCodecTest {

    private ExtParamsCodec codec;

    @BeforeEach
    void setUp() {
        codec = new ExtParamsCodec(JsonMapper.builder().build());
    }

    @Test
    void normalizeForChannelRoundTripKeepsStructure() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("apiVersion", "2024-06-01");
        params.put("headers", Map.of("x-tenant", "dayixia"));
        params.put("timeoutSeconds", 60);

        String json = codec.normalizeForChannel(params);

        assertThat(json).doesNotContain("\n");
        assertThat(codec.decode(json)).isEqualTo(params);
    }

    @Test
    void normalizeForModelKeepsNestedArrayAndObject() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("top_p", 0.9);
        params.put("reasoning", Map.of("effort", "medium"));
        params.put("stop", List.of("a", "b"));

        String json = codec.normalizeForModel(params);

        assertThat(codec.decode(json)).isEqualTo(params);
    }

    @Test
    void normalizeForChannelAccountKeepsStructure() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sandbox", false);
        params.put("tags", List.of("a", "b"));
        params.put("nested", Map.of("region", "cn"));

        String json = codec.normalizeForChannelAccount(params);

        assertThat(codec.decode(json)).isEqualTo(params);
    }

    @Test
    void nullParamsAreTreatedAsEmptyObject() {
        assertThat(codec.normalizeForChannel(null)).isEqualTo("{}");
        assertThat(codec.normalizeForModel(null)).isEqualTo("{}");
        assertThat(codec.normalizeForChannelAccount(null)).isEqualTo("{}");
        assertThat(codec.decode("{}")).isEmpty();
    }

    @Test
    void emptyMapIsSerializedAsEmptyObject() {
        assertThat(codec.normalizeForChannel(Map.of())).isEqualTo("{}");
        assertThat(codec.normalizeForModel(Map.of())).isEqualTo("{}");
        assertThat(codec.normalizeForChannelAccount(Map.of())).isEqualTo("{}");
    }

    @Test
    void twoLevelsOfNestingAreAccepted() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", Map.of("b", 1));

        assertThatCode(() -> codec.normalizeForModel(params)).doesNotThrowAnyException();
    }

    @Test
    void threeLevelsOfNestingAreAccepted() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", Map.of("b", Map.of("c", 1)));

        assertThatCode(() -> codec.normalizeForModel(params)).doesNotThrowAnyException();
    }

    @Test
    void fourLevelsOfNestingAreRejected() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", Map.of("b", Map.of("c", Map.of("d", 1))));

        assertThatThrownBy(() -> codec.normalizeForModel(params))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void tooManyTopLevelKeysAreRejected() {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i < 32; i++) {
            params.put("k" + i, i);
        }
        assertThatCode(() -> codec.normalizeForModel(params)).doesNotThrowAnyException();

        params.put("k32", 32);
        assertThatThrownBy(() -> codec.normalizeForModel(params))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void invalidKeyNamesAreRejected() {
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("1abc", 1)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("top p", 1)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("温度", "30")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void sensitiveKeyNamesAreRejected() {
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("apiKey", "sk-1")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannelAccount(Map.of("accessToken", "t")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("client_secret", "s")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void sensitiveKeyNamesAreRejectedInsideNestedObjects() {
        assertThatThrownBy(() -> codec.normalizeForModel(Map.of("headers", Map.of("secretValue", "s"))))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannelAccount(Map.of("nested", Map.of("appSecret", "x"))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void aiChannelReservedKeysAreRejectedIgnoringCase() {
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("baseUrl", "x")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("BaseUrl", "x")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("protocol", "x")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannel(Map.of("name", "x")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void aiModelReservedKeysAreRejectedIgnoringCase() {
        assertThatThrownBy(() -> codec.normalizeForModel(Map.of("temperature", 0.5)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForModel(Map.of("model", "x")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForModel(Map.of("Stream", true)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void channelAccountReservedKeysAreRejectedIgnoringCase() {
        assertThatThrownBy(() -> codec.normalizeForChannelAccount(Map.of("ChannelType", "QQ")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannelAccount(Map.of("sort", 1)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalizeForChannelAccount(Map.of("credential", "x")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void sameKeyCanBeReservedInOnlyOneScope() {
        assertThatThrownBy(() -> codec.normalizeForChannelAccount(Map.of("credential", "x")))
                .isInstanceOf(BusinessException.class);

        assertThatCode(() -> codec.normalizeForModel(Map.of("credential", "x")))
                .doesNotThrowAnyException();
    }

    @Test
    void skillMetadataAllowsAuthorAndLicense() {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("author", "dayixia");
        metadata.put("license", "MIT");

        assertThat(codec.decode(codec.normalizeForSkillMetadata(metadata))).isEqualTo(metadata);
    }

    @Test
    void skillMetadataStillEnforcesShapeRules() {
        assertThatThrownBy(() -> codec.normalizeForSkillMetadata(Map.of("1abc", 1)))
                .isInstanceOf(BusinessException.class);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", null);
        assertThatThrownBy(() -> codec.normalizeForSkillMetadata(params))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void nullValueIsRejected() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", null);

        assertThatThrownBy(() -> codec.normalizeForModel(params))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void serializedLengthOverLimitIsRejected() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", "x".repeat(5000));

        assertThatThrownBy(() -> codec.normalizeForModel(params))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void unsupportedValueTypeIsRejected() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("a", new Object());

        assertThatThrownBy(() -> codec.normalizeForModel(params))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void decodeBlankReturnsEmptyObject() {
        assertThat(codec.decode(null)).isEmpty();
        assertThat(codec.decode("")).isEmpty();
        assertThat(codec.decode("   ")).isEmpty();
    }

    @Test
    void decodeInvalidJsonReturnsEmptyObject() {
        assertThat(codec.decode("{bad json")).isEmpty();
    }

    @Test
    void decodeNonObjectJsonReturnsEmptyObject() {
        assertThat(codec.decode("[1,2,3]")).isEmpty();
        assertThat(codec.decode("\"text\"")).isEmpty();
    }

    @Test
    void decodeReturnsImmutableView() {
        Map<String, Object> decoded = codec.decode("{\"a\":1}");

        assertThatThrownBy(() -> decoded.put("b", 2)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void numericBooleanAndArrayValuesKeepTheirTypes() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("ratio", 0.5);
        params.put("enabled", true);
        params.put("tags", new ArrayList<>(List.of("a", "b")));

        Map<String, Object> decoded = codec.decode(codec.normalizeForModel(params));

        assertThat(decoded.get("ratio")).isEqualTo(0.5);
        assertThat(decoded.get("enabled")).isEqualTo(true);
        assertThat(decoded.get("tags")).isEqualTo(List.of("a", "b"));
    }
}
