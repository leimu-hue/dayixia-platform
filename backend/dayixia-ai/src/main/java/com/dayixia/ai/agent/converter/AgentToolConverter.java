package com.dayixia.ai.agent.converter;

import com.dayixia.ai.agent.api.model.AgentToolGroupVO;
import com.dayixia.ai.agent.api.model.AgentToolVO;
import com.dayixia.ai.tool.ToolGroupInfo;

import java.util.List;

/**
 * 工具目录领域对象到管理端出参的转换。
 *
 * <p>只做字段搬运，不读数据库、不做业务判断。
 */
public final class AgentToolConverter {

    private AgentToolConverter() {
    }

    /**
     * 工具组列表转出参。
     *
     * @param groups 工具组
     * @return 管理端工具组出参
     */
    public static List<AgentToolGroupVO> toVOList(List<ToolGroupInfo> groups) {
        return groups.stream()
                .map(AgentToolConverter::toVO)
                .toList();
    }

    private static AgentToolGroupVO toVO(ToolGroupInfo group) {
        List<AgentToolVO> tools = group.tools().stream()
                .map(tool -> new AgentToolVO(tool.name(), tool.description(), tool.requiresSandbox()))
                .toList();
        return new AgentToolGroupVO(group.group(), group.description(), group.requiresSandbox(), tools);
    }
}
