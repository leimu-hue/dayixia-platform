package com.dayixia.ai.channel.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 渠道扩展参数测试（对应测试计划 4.2）。
 */
class ChannelExtParamsCodecTest {

    private ChannelExtParamsCodec codec;

    @BeforeEach
    void setUp() {
        codec = new ChannelExtParamsCodec(JsonMapper.builder().build());
    }

    @Test
    void normalizeAndDecodeKeepStructure() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sandbox", false);
        params.put("tags", List.of("a", "b"));
        params.put("nested", Map.of("region", "cn"));

        String json = codec.normalize(params);

        assertThat(codec.decode(json)).isEqualTo(params);
    }

    @Test
    void nullNormalizesToEmptyObject() {
        assertThat(codec.normalize(null)).isEqualTo("{}");
        assertThat(codec.normalize(Map.of())).isEqualTo("{}");
    }

    @Test
    void sensitiveKeyIsRejected() {
        assertThatThrownBy(() -> codec.normalize(Map.of("appToken", "x")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> codec.normalize(Map.of("nested", Map.of("appSecret", "x"))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void reservedKeyIsRejectedIgnoringCase() {
        assertThatThrownBy(() -> codec.normalize(Map.of("ChannelType", "QQ")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.normalize(Map.of("sort", 1)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void tooManyTopLevelKeysAreRejected() {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i < 33; i++) {
            params.put("field" + i, i);
        }

        assertThatThrownBy(() -> codec.normalize(params))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void tooDeepNestingIsRejected() {
        Map<String, Object> level3 = Map.of("v", "x");
        Map<String, Object> level2 = Map.of("c", level3);
        Map<String, Object> level1 = Map.of("b", level2);

        assertThatThrownBy(() -> codec.normalize(Map.of("a", level1)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void decodeBrokenJsonReturnsEmpty() {
        assertThat(codec.decode("not-json")).isEmpty();
        assertThat(codec.decode(null)).isEmpty();
    }
}
