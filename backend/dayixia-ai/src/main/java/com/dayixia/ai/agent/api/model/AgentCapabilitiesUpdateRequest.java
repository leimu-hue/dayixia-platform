package com.dayixia.ai.agent.api.model;

import java.util.List;

/**
 * 保存智能体能力挂载入参。
 *
 * @param skillIds 技能 ID 列表，默认空
 * @param toolKeys 工具名列表，默认空；同组工具必须齐全
 */
public record AgentCapabilitiesUpdateRequest(List<Long> skillIds, List<String> toolKeys) {
}
