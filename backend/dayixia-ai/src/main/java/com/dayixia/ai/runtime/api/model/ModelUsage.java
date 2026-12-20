package com.dayixia.ai.runtime.api.model;

/**
 * 单次模型调用的 token 用量。
 *
 * @param callNo              本轮调用序号，从 1 开始
 * @param usageType           调用用途代码
 * @param modelId             模型 ID 快照
 * @param modelName           模型名称快照
 * @param promptTokens        prompt token 数
 * @param completionTokens    completion token 数
 * @param source              token 来源代码
 */
public record ModelUsage(
        Integer callNo,
        String usageType,
        Long modelId,
        String modelName,
        long promptTokens,
        long completionTokens,
        String source) {
}
