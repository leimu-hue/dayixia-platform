package com.dayixia.ai.modelconfig.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 模型实体派生判断测试：默认标记为 1 才算默认模型，启用状态只看状态值，null 均不算。
 */
class AiModelTest {

    @Test
    void isDefaultModel_flagIsDefaultYes_returnsTrue() {
        assertThat(model(AiModel.DEFAULT_YES).isDefaultModel()).isTrue();
    }

    @Test
    void isDefaultModel_flagNotDefault_returnsFalse() {
        assertThat(model(AiModel.DEFAULT_NO).isDefaultModel()).isFalse();
        assertThat(model(null).isDefaultModel()).isFalse();
    }

    @Test
    void isEnabled_statusEnabled_returnsTrue() {
        AiModel model = new AiModel();
        model.setStatus(AiModel.STATUS_ENABLED);
        assertThat(model.isEnabled()).isTrue();
    }

    @Test
    void isEnabled_statusDisabledOrMissing_returnsFalse() {
        AiModel disabled = new AiModel();
        disabled.setStatus(AiModel.STATUS_DISABLED);
        assertThat(disabled.isEnabled()).isFalse();
        assertThat(new AiModel().isEnabled()).isFalse();
    }

    private AiModel model(Integer defaultFlag) {
        AiModel model = new AiModel();
        model.setIsDefault(defaultFlag);
        return model;
    }
}
