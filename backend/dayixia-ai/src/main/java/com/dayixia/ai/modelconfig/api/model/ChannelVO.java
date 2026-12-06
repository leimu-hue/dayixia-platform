package com.dayixia.ai.modelconfig.api.model;

import java.util.Map;

/**
 * 通道出参。
 *
 * <p>密钥只返回脱敏值与“是否已配置”，不返回明文与密文；扩展参数无配置时为空对象。
 */
public record ChannelVO(
        Long id,
        String brand,
        String name,
        String protocol,
        String baseUrl,
        String apiKeyMasked,
        boolean apiKeyConfigured,
        Map<String, Object> extParams,
        Integer status,
        Integer sort,
        int modelCount,
        String createTime,
        String updateTime) {
}
