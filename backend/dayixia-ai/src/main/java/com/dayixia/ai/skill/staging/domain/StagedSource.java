package com.dayixia.ai.skill.staging.domain;

import com.dayixia.ai.skill.domain.SkillSourcePayload;

/**
 * 重新同步流程使用的暂存来源。
 *
 * @param batchId           一次性批次标识
 * @param packageResourceId 来源包资源 ID
 * @param source            来源元数据
 * @param fileName          下载文件名，用于单文件来源命名校验
 */
public record StagedSource(String batchId, Long packageResourceId, SkillSourcePayload source, String fileName) {
}
