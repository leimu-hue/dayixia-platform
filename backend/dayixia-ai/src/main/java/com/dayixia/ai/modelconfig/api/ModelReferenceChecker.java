package com.dayixia.ai.modelconfig.api;

import java.util.Collection;

/**
 * 模型引用计数：由智能体模块实现，供模型模块停用 / 删除前检查。
 *
 * <p>引用方统一为「未删除智能体」，包含停用智能体。
 */
public interface ModelReferenceChecker {

    /**
     * 统计引用该模型的未删除智能体数。
     *
     * @param modelId 模型 ID
     * @return 去重后的智能体数
     */
    long countByModelId(Long modelId);

    /**
     * 统计引用任一模型的未删除智能体数（按智能体去重）。
     *
     * @param modelIds 模型 ID 集合
     * @return 去重后的智能体数
     */
    long countByModelIds(Collection<Long> modelIds);
}
