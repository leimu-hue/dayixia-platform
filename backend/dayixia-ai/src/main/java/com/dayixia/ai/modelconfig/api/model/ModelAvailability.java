package com.dayixia.ai.modelconfig.api.model;

/**
 * 模型可用性快照：供智能体校验挂载模型与运行时解析使用。
 *
 * <p>只携带可用性判断需要的字段，不包含密钥、扩展参数等调用配置。
 *
 * @param id             模型 ID
 * @param displayName    模型展示名
 * @param modelEnabled   模型是否启用
 * @param channelEnabled 所属通道是否启用
 * @param outputText     输出模态是否包含文本
 */
public record ModelAvailability(
        Long id,
        String displayName,
        boolean modelEnabled,
        boolean channelEnabled,
        boolean outputText) {

    /**
     * 模型与通道均启用且输出含文本时才算可用。
     *
     * @return 可用时为 true
     */
    public boolean available() {
        return modelEnabled && channelEnabled && outputText;
    }
}
