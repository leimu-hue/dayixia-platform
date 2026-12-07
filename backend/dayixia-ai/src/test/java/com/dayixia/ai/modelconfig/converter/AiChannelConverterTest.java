package com.dayixia.ai.modelconfig.converter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ChannelVO;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.impl.support.ExtParamsCodec;
import com.dayixia.common.enums.EnabledStatus;

import tools.jackson.databind.json.JsonMapper;

/**
 * 通道实体转出参测试：时间格式、扩展参数解析与脏数据兜底；枚举按库值输出。
 */
class AiChannelConverterTest {

    private final ExtParamsCodec codec = new ExtParamsCodec(JsonMapper.builder().build());
    private final AiChannelConverter converter = new AiChannelConverterImpl(codec);

    @Test
    void convertsEntityWithExtParamsAndFormattedTimes() {
        AiChannel channel = channel("{\"apiVersion\":\"2024-06-01\",\"headers\":{\"x-tenant\":\"dayixia\"}}");

        ChannelVO vo = converter.toVO(channel, "****3f9a", true, 3);

        assertThat(vo.id()).isEqualTo(1L);
        assertThat(vo.brand()).isEqualTo("小米");
        assertThat(vo.name()).isEqualTo("小米 MiMo 主通道");
        assertThat(vo.protocol()).isEqualTo("OPENAI_COMPATIBLE");
        assertThat(vo.baseUrl()).isEqualTo("https://api.xiaomimimo.com/v1");
        assertThat(vo.apiKeyMasked()).isEqualTo("****3f9a");
        assertThat(vo.apiKeyConfigured()).isTrue();
        assertThat(vo.extParams()).isEqualTo(Map.of("apiVersion", "2024-06-01",
                "headers", Map.of("x-tenant", "dayixia")));
        assertThat(vo.status()).isEqualTo(EnabledStatus.ENABLED.code());
        assertThat(vo.sort()).isZero();
        assertThat(vo.modelCount()).isEqualTo(3);
        assertThat(vo.createTime()).isEqualTo("2026-12-06 10:00:00");
        assertThat(vo.updateTime()).isEqualTo("2026-12-06 10:05:00");
    }

    @Test
    void nullExtParamsBecomesEmptyObject() {
        AiChannel channel = channel(null);

        assertThat(converter.toVO(channel, "", false, 0).extParams()).isEmpty();
    }

    @Test
    void malformedExtParamsBecomesEmptyObject() {
        AiChannel channel = channel("{bad json");

        ChannelVO vo = converter.toVO(channel, "", false, 0);

        assertThat(vo.extParams()).isEmpty();
        assertThat(vo.createTime()).isEqualTo("2026-12-06 10:00:00");
    }

    private AiChannel channel(String extParams) {
        AiChannel channel = new AiChannel();
        channel.setId(1L);
        channel.setBrand("小米");
        channel.setName("小米 MiMo 主通道");
        channel.setProtocol(ModelProtocol.OPENAI_COMPATIBLE);
        channel.setBaseUrl("https://api.xiaomimimo.com/v1");
        channel.setApiKeyCipher("cipher");
        channel.setExtParams(extParams);
        channel.setStatus(EnabledStatus.ENABLED);
        channel.setSort(0);
        channel.setCreateTime(LocalDateTime.of(2026, 12, 6, 10, 0, 0));
        channel.setUpdateTime(LocalDateTime.of(2026, 12, 6, 10, 5, 0));
        return channel;
    }
}
