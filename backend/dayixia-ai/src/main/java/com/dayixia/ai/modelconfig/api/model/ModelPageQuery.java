package com.dayixia.ai.modelconfig.api.model;

import com.dayixia.ai.modelconfig.api.enums.Modality;

/**
 * 模型分页查询条件。
 *
 * <p>分页参数越界不在本对象内纠正，由 AiModelService 统一归一化。
 */
public record ModelPageQuery(Long channelId, Integer page, Integer size, String keyword, Integer status,
                             Modality outputModality) {

    public ModelPageQuery(Long channelId, Integer page, Integer size, String keyword, Integer status) {
        this(channelId, page, size, keyword, status, null);
    }
}
