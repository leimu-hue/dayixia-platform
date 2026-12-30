package com.dayixia.ai.modelconfig.api.model;

import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 出入参 Bean Validation 边界测试（对应测试计划 2.2 边界用例与第四节）。
 */
class RequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void channelNameLengthBoundary() {
        assertThat(violations(channel("n".repeat(64), "https://api.example.com/v1"))).isEmpty();
        assertThat(violations(channel("n".repeat(65), "https://api.example.com/v1"))).isNotEmpty();
    }

    @Test
    void channelBrandLengthBoundary() {
        assertThat(violations(channelWithBrand("b".repeat(32)))).isEmpty();
        assertThat(violations(channelWithBrand("b".repeat(33)))).isNotEmpty();
    }

    @Test
    void channelBaseUrlProtocolAndLengthBoundary() {
        assertThat(violations(channel("channel", "http://api.example.com/v1"))).isEmpty();
        assertThat(violations(channel("channel", "ftp://api.example.com"))).isNotEmpty();
        assertThat(violations(channel("channel", "api.example.com"))).isNotEmpty();
        assertThat(violations(channel("channel", "https://" + "a".repeat(247)))).isEmpty();
        assertThat(violations(channel("channel", "https://" + "a".repeat(248)))).isNotEmpty();
    }

    @Test
    void channelApiKeyLengthBoundary() {
        assertThat(violations(channelWithApiKey("k"))).isEmpty();
        assertThat(violations(channelWithApiKey("k".repeat(256)))).isEmpty();
        assertThat(violations(channelWithApiKey("k".repeat(257)))).isNotEmpty();
    }

    @Test
    void channelSortBoundary() {
        assertThat(violations(channelWithSort(0))).isEmpty();
        assertThat(violations(channelWithSort(9999))).isEmpty();
        assertThat(violations(channelWithSort(10000))).isNotEmpty();
    }

    @Test
    void modelKeyCharacterSetAndLengthBoundary() {
        assertThat(violations(model("Qwen/Qwen2.5-72B-Instruct"))).isEmpty();
        assertThat(violations(model("MiMo-V2.5-Pro"))).isEmpty();
        assertThat(violations(model("a b"))).isNotEmpty();
        assertThat(violations(model("m".repeat(64)))).isEmpty();
        assertThat(violations(model("m".repeat(65)))).isNotEmpty();
    }

    @Test
    void modelTemperatureBoundary() {
        assertThat(violations(modelWithTemperature("0.00"))).isEmpty();
        assertThat(violations(modelWithTemperature("2.00"))).isEmpty();
        assertThat(violations(modelWithTemperature("2.01"))).isNotEmpty();
        assertThat(violations(modelWithTemperature("-0.01"))).isNotEmpty();
    }

    @Test
    void modelMaxTokensBoundary() {
        assertThat(violations(modelWithMaxTokens(0))).isEmpty();
        assertThat(violations(modelWithMaxTokens(131072))).isEmpty();
        assertThat(violations(modelWithMaxTokens(131073))).isNotEmpty();
    }

    @Test
    void modelContextWindowTokensBoundary() {
        assertThat(violations(modelWithContextWindowTokens(1))).isEmpty();
        assertThat(violations(modelWithContextWindowTokens(262144))).isEmpty();
        assertThat(violations(modelWithContextWindowTokens(10000000))).isEmpty();
        assertThat(violations(modelWithContextWindowTokens(0))).isNotEmpty();
        assertThat(violations(modelWithContextWindowTokens(10000001))).isNotEmpty();
    }

    @Test
    void modelModalitiesMustNotBeEmpty() {
        ModelCreateRequest request = new ModelCreateRequest(1L, "model", "展示名",
                List.of(), List.of(), null, null, null, null, null);

        assertThat(violations(request)).hasSizeGreaterThanOrEqualTo(2);
    }

    private Set<ConstraintViolation<ChannelCreateRequest>> violations(ChannelCreateRequest request) {
        return validator.validate(request);
    }

    private Set<ConstraintViolation<ModelCreateRequest>> violations(ModelCreateRequest request) {
        return validator.validate(request);
    }

    private ChannelCreateRequest channel(String name, String baseUrl) {
        return new ChannelCreateRequest("小米", name, ModelProtocol.OPENAI_COMPATIBLE, baseUrl,
                "sk-plain", Map.of(), 0);
    }

    private ChannelCreateRequest channelWithBrand(String brand) {
        return new ChannelCreateRequest(brand, "channel", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "sk-plain", Map.of(), 0);
    }

    private ChannelCreateRequest channelWithApiKey(String apiKey) {
        return new ChannelCreateRequest("小米", "channel", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", apiKey, Map.of(), 0);
    }

    private ChannelCreateRequest channelWithSort(int sort) {
        return new ChannelCreateRequest("小米", "channel", ModelProtocol.OPENAI_COMPATIBLE,
                "https://api.example.com/v1", "sk-plain", Map.of(), sort);
    }

    private ModelCreateRequest model(String modelKey) {
        return new ModelCreateRequest(1L, modelKey, "展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, null, Map.of(), 0);
    }

    private ModelCreateRequest modelWithTemperature(String temperature) {
        return new ModelCreateRequest(1L, "model", "展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), new BigDecimal(temperature), null, null, Map.of(), 0);
    }

    private ModelCreateRequest modelWithMaxTokens(int maxTokens) {
        return new ModelCreateRequest(1L, "model", "展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, maxTokens, null, Map.of(), 0);
    }

    private ModelCreateRequest modelWithContextWindowTokens(int contextWindowTokens) {
        return new ModelCreateRequest(1L, "model", "展示名",
                List.of(Modality.TEXT), List.of(Modality.TEXT), null, null, contextWindowTokens, Map.of(), 0);
    }
}
