package com.dayixia.ai.modelconfig.converter;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.model.ModelVO;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.impl.support.ExtParamsCodec;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;

import tools.jackson.databind.json.JsonMapper;

/**
 * 模型实体转出参测试：模态解析、默认标记、时间格式与扩展参数解析；枚举按库值输出。
 */
class AiModelConverterTest {

    private final ExtParamsCodec codec = new ExtParamsCodec(JsonMapper.builder().build());
    private final AiModelConverter converter = new AiModelConverterImpl(codec);

    @Test
    void convertsEntityWithModalitiesAndDefaultFlag() {
        AiModel model = model("TEXT,IMAGE", "TEXT", YesNo.YES);
        model.setExtParams("{\"top_p\":0.9,\"reasoning\":{\"effort\":\"medium\"}}");

        ModelVO vo = converter.toVO(model, "小米 MiMo 主通道");

        assertThat(vo.id()).isEqualTo(10L);
        assertThat(vo.channelId()).isEqualTo(1L);
        assertThat(vo.channelName()).isEqualTo("小米 MiMo 主通道");
        assertThat(vo.modelKey()).isEqualTo("MiMo-V2.5-Pro");
        assertThat(vo.displayName()).isEqualTo("MiMo V2.5 Pro");
        assertThat(vo.inputModalities()).containsExactly(Modality.TEXT, Modality.IMAGE);
        assertThat(vo.outputModalities()).containsExactly(Modality.TEXT);
        assertThat(vo.temperature()).isEqualByComparingTo("1.00");
        assertThat(vo.maxTokens()).isZero();
        assertThat(vo.extParams()).isEqualTo(Map.of("top_p", 0.9,
                "reasoning", Map.of("effort", "medium")));
        assertThat(vo.defaultModel()).isTrue();
        assertThat(vo.status()).isEqualTo(EnabledStatus.ENABLED.code());
        assertThat(vo.createTime()).isEqualTo("2026-12-06 11:00:00");
        assertThat(vo.updateTime()).isEqualTo("2026-12-06 11:00:00");
    }

    @Test
    void nonDefaultFlagMapsToFalse() {
        assertThat(converter.toVO(model("TEXT", "TEXT", YesNo.NO), "").defaultModel()).isFalse();
    }

    @Test
    void unknownModalityInStorageIsSkipped() {
        ModelVO vo = converter.toVO(model("TEXT,VIDEO_2,IMAGE", "TEXT", YesNo.NO), "");

        assertThat(vo.inputModalities()).containsExactly(Modality.TEXT, Modality.IMAGE);
    }

    @Test
    void nullExtParamsBecomesEmptyObject() {
        assertThat(converter.toVO(model("TEXT", "TEXT", YesNo.NO), "").extParams()).isEmpty();
    }

    private AiModel model(String inputModalities, String outputModalities, YesNo isDefault) {
        AiModel model = new AiModel();
        model.setId(10L);
        model.setChannelId(1L);
        model.setModelKey("MiMo-V2.5-Pro");
        model.setDisplayName("MiMo V2.5 Pro");
        model.setInputModalities(inputModalities);
        model.setOutputModalities(outputModalities);
        model.setTemperature(new BigDecimal("1.00"));
        model.setMaxTokens(0);
        model.setIsDefault(isDefault);
        model.setStatus(EnabledStatus.ENABLED);
        model.setSort(0);
        model.setCreateTime(LocalDateTime.of(2026, 12, 6, 11, 0, 0));
        model.setUpdateTime(LocalDateTime.of(2026, 12, 6, 11, 0, 0));
        return model;
    }
}
