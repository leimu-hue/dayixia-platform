package com.dayixia.ai.agent.support;

import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.agent.api.model.AgentCompactionUpdateRequest;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 智能体压缩配置编解码、校验与阈值换算测试。
 */
class AgentCompactionConfigCodecTest {

    private final AgentCompactionConfigCodec codec = new AgentCompactionConfigCodec(JsonMapper.builder().build());

    @Test
    void decodeNullBlankAndEmptyObjectReturnsDefault() {
        for (String raw : new String[]{null, "", "  ", "{}"}) {
            AgentCompactionConfig config = codec.decode(raw);
            assertThat(config.triggerType()).isEqualTo(CompactionTriggerType.TOKEN_COUNT);
            assertThat(config.triggerValue()).isEqualTo(24000);
            assertThat(config.compactionMode()).isEqualTo(CompactionMode.WINDOW);
            assertThat(config.windowSize()).isEqualTo(40);
            assertThat(config.compactionPrompt()).isEmpty();
        }
    }

    @Test
    void encodeAndDecodeRoundTripKeepsFields() {
        AgentCompactionConfig config = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 80,
                CompactionMode.MODEL_SUMMARY, 20, "请总结对话");

        String json = codec.encode(config);

        assertThat(json)
                .contains("\"triggerType\":\"CONTEXT_PERCENT\"")
                .contains("\"compactionMode\":\"MODEL_SUMMARY\"")
                .contains("\"compactionPrompt\":\"请总结对话\"");
        assertThat(codec.decode(json)).isEqualTo(config);
    }

    @Test
    void validateModelSummaryRequiresNonBlankPromptWithin16Kb() {
        assertThatThrownBy(() -> codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.MODEL_SUMMARY, 40, "   ")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.MODEL_SUMMARY, 40, "a".repeat(16385))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        AgentCompactionConfig ok = codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.MODEL_SUMMARY, 40, "a".repeat(16384)));
        assertThat(ok.compactionPrompt()).hasSize(16384);
    }

    @Test
    void validateWindowModeAllowsEmptyPrompt() {
        AgentCompactionConfig config = codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.WINDOW, 40, ""));

        assertThat(config.compactionMode()).isEqualTo(CompactionMode.WINDOW);
        assertThat(config.compactionPrompt()).isEmpty();
    }

    @Test
    void validateModelSummaryDoesNotRequireWindowSize() {
        AgentCompactionConfig omitted = codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 24000, CompactionMode.MODEL_SUMMARY, null, "请总结对话"));
        AgentCompactionConfig nonPositive = codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.CONTEXT_PERCENT, 80, CompactionMode.MODEL_SUMMARY, 0, "请总结对话"));

        assertThat(omitted.windowSize()).isEqualTo(AgentCompactionConfig.DEFAULT_WINDOW_SIZE);
        assertThat(nonPositive.windowSize()).isEqualTo(AgentCompactionConfig.DEFAULT_WINDOW_SIZE);
    }

    @Test
    void validateRejectsInvalidEnumsAndRanges() {
        assertThatThrownBy(() -> codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 0, CompactionMode.WINDOW, 40, "")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.CONTEXT_PERCENT, 101, CompactionMode.WINDOW, 40, "")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 1, CompactionMode.WINDOW, 0, "")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.validate(new AgentCompactionUpdateRequest(
                CompactionTriggerType.TOKEN_COUNT, 1, null, 40, "")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> codec.decode("{\"triggerType\":\"UNKNOWN\"}"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void disabledConfigDefaultsModeAndWindow() {
        AgentCompactionConfig config = codec.validate(new AgentCompactionUpdateRequest(
                null, null, null, null, ""));

        assertThat(config.triggerType()).isNull();
        assertThat(config.triggerValue()).isZero();
        assertThat(config.compactionMode()).isEqualTo(CompactionMode.WINDOW);
        assertThat(config.windowSize()).isEqualTo(40);
    }

    @Test
    void effectiveThresholdConvertsPercentAndToken() {
        AgentCompactionConfig percent = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 80,
                CompactionMode.WINDOW, 40, "");
        assertThat(AgentCompactionConfig.effectiveTokenThreshold(percent, model(262144))).isEqualTo(209715);
        AgentCompactionConfig onePercent = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 1,
                CompactionMode.WINDOW, 40, "");
        assertThat(AgentCompactionConfig.effectiveTokenThreshold(onePercent, model(262144))).isEqualTo(2621);
        AgentCompactionConfig full = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 100,
                CompactionMode.WINDOW, 40, "");
        assertThat(AgentCompactionConfig.effectiveTokenThreshold(full, model(1000))).isEqualTo(1000);
        AgentCompactionConfig floor = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 33,
                CompactionMode.WINDOW, 40, "");
        assertThat(AgentCompactionConfig.effectiveTokenThreshold(floor, model(1000))).isEqualTo(330);
        AgentCompactionConfig tokens = new AgentCompactionConfig(CompactionTriggerType.TOKEN_COUNT, 24000,
                CompactionMode.WINDOW, 40, "");
        assertThat(AgentCompactionConfig.effectiveTokenThreshold(tokens, model(1000))).isEqualTo(24000);
        AgentCompactionConfig disabled = new AgentCompactionConfig(null, 0, CompactionMode.WINDOW, 40, "");
        assertThat(AgentCompactionConfig.effectiveTokenThreshold(disabled, model(1000))).isZero();
    }

    @Test
    void effectiveThresholdRejectsMissingMaxContextForPercent() {
        AgentCompactionConfig percent = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 80,
                CompactionMode.WINDOW, 40, "");

        assertThatThrownBy(() -> AgentCompactionConfig.effectiveTokenThreshold(percent, model(0)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED));
    }

    private ModelCallConfig model(int context) {
        return new ModelCallConfig(ModelProtocol.OPENAI_COMPATIBLE, "http://localhost", "m", "k",
                null, null, null, Duration.ofSeconds(5), context);
    }
}
