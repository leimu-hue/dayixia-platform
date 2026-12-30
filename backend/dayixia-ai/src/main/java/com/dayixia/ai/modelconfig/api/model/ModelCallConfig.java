package com.dayixia.ai.modelconfig.api.model;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

/**
 * 运行时模型调用配置：仅限 {@code dayixia-ai} 模块内部运行时使用。
 *
 * @param protocol       接入协议
 * @param baseUrl        通道接口基址
 * @param modelKey       厂商模型标识
 * @param apiKey         解密后的 API Key
 * @param temperature    温度
 * @param maxTokens      最大输出 token，0 表示模型默认
 * @param extParams      模型扩展参数
 * @param defaultTimeout 默认请求超时
 * @param contextWindowTokens 模型最大上下文 token 数
 */
public record ModelCallConfig(
        ModelProtocol protocol,
        String baseUrl,
        String modelKey,
        String apiKey,
        BigDecimal temperature,
        Integer maxTokens,
        Map<String, Object> extParams,
        Duration defaultTimeout,
        Integer contextWindowTokens) {
}
