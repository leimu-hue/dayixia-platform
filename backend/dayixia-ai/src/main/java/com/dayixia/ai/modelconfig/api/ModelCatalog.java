package com.dayixia.ai.modelconfig.api;

import com.dayixia.ai.modelconfig.api.model.ModelAvailability;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;

import java.util.Collection;
import java.util.Map;

/**
 * 模型运行契约：供智能体读取模型可用性、展示名并在保存前锁定模型行。
 *
 * <p>实现类在模型模块；智能体模块只依赖本接口，不直接访问模型与通道表。
 */
public interface ModelCatalog {

    /**
     * 按 ID 查未删除模型的可用性。
     *
     * @param modelId 模型 ID
     * @return 可用性；模型或所属通道不存在返回 null
     */
    ModelAvailability checkAvailable(Long modelId);

    /**
     * 批量查询模型可用性，避免详情逐条查库。
     *
     * @param modelIds 模型 ID 集合
     * @return 模型 ID 到可用性的映射；模型或所属通道不存在的不在结果中
     */
    Map<Long, ModelAvailability> checkAvailability(Collection<Long> modelIds);

    /**
     * 批量查询模型展示名，避免列表逐条查库。
     *
     * @param modelIds 模型 ID 集合
     * @return 模型 ID 到展示名的映射；已删除或不存在的模型不在结果中
     */
    Map<Long, String> findDisplayNames(Collection<Long> modelIds);

    /**
     * 批量查询模型所属通道名称，用于区分不同提供商的同名模型。
     *
     * @param modelIds 模型 ID 集合
     * @return 模型 ID 到通道名称的映射；已删除或不存在的模型不在结果中
     */
    Map<Long, String> findChannelNames(Collection<Long> modelIds);

    /**
     * 查询运行时模型调用配置。
     *
     * @param modelId 模型 ID
     * @return 调用配置；模型或通道不存在、停用、配置缺失或密钥不可解密时返回 null
     */
    ModelCallConfig findCallConfig(Long modelId);

    /**
     * 查询模型最大上下文 token 数。
     *
     * @param modelId 模型 ID
     * @return 最大上下文 token 数；模型不存在返回 null
     */
    Integer findContextWindowTokens(Long modelId);

    /**
     * 锁定模型行，用于智能体保存时与被引用模型停用 / 删除串行化。
     *
     * @param modelId 模型 ID
     */
    void lockForReference(Long modelId);
}
