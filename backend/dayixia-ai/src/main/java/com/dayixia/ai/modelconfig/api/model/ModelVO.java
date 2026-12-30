package com.dayixia.ai.modelconfig.api.model;

import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 模型出参。
 *
 * <p>模态以列表返回；扩展参数无配置时为空对象；isDefault 表示是否为平台默认模型。
 */
public record ModelVO(
        Long id,
        Long channelId,
        String channelName,
        String modelKey,
        String displayName,
        List<Modality> inputModalities,
        List<Modality> outputModalities,
        BigDecimal temperature,
        Integer maxTokens,
        Integer contextWindowTokens,
        Map<String, Object> extParams,
        @JsonProperty("isDefault") boolean defaultModel,
        Integer status,
        Integer sort,
        String createTime,
        String updateTime) {
}
