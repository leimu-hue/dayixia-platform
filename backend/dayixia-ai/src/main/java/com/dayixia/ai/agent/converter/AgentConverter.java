package com.dayixia.ai.agent.converter;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.agent.api.model.AgentDetailVO;
import com.dayixia.ai.agent.api.model.AgentModelVO;
import com.dayixia.ai.agent.api.model.AgentSkillVO;
import com.dayixia.ai.agent.api.model.AgentVO;
import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.common.mapping.MappingSupport;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/**
 * 智能体实体与出参转换（MapStruct）。
 *
 * <p>默认模型、计数、绑定标记与推荐问题由服务层计算后传入；转换器不读数据库、不做业务校验。
 */
@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR,
        unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AgentConverter extends MappingSupport {

    /**
     * 实体转摘要。
     *
     * @param agent            智能体实体
     * @param modelId          默认模型 ID
     * @param modelName        默认模型展示名
     * @param modelChannelName 默认模型所属通道名称
     * @param modelCount       已绑定模型数量
     * @param skillCount       挂载技能数
     * @param toolCount        挂载工具数
     * @param bound            是否被渠道账号绑定
     * @return 智能体摘要
     */
    @Mapping(target = "status", source = "agent.status", qualifiedByName = "statusCode")
    @Mapping(target = "updateTime", source = "agent.updateTime", qualifiedByName = "formatTime")
    @Mapping(target = "modelId", source = "modelId")
    @Mapping(target = "modelName", source = "modelName")
    @Mapping(target = "modelChannelName", source = "modelChannelName")
    @Mapping(target = "modelCount", source = "modelCount")
    @Mapping(target = "skillCount", source = "skillCount")
    @Mapping(target = "toolCount", source = "toolCount")
    @Mapping(target = "bound", source = "bound")
    AgentVO toVO(AiAgent agent, Long modelId, String modelName, String modelChannelName, int modelCount,
                 int skillCount, int toolCount, boolean bound);

    /**
     * 实体转详情。
     *
     * @param agent            智能体实体
     * @param modelId          默认模型 ID
     * @param modelName        默认模型展示名
     * @param modelChannelName 默认模型所属通道名称
     * @param models           已绑定模型
     * @param skills           挂载技能
     * @param toolKeys         挂载工具名
     * @param questions        推荐问题
     * @param bound            是否被渠道账号绑定
     * @param compactionConfig 上下文压缩配置
     * @return 智能体详情
     */
    @Mapping(target = "status", source = "agent.status", qualifiedByName = "statusCode")
    @Mapping(target = "createTime", source = "agent.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "agent.updateTime", qualifiedByName = "formatTime")
    @Mapping(target = "modelId", source = "modelId")
    @Mapping(target = "modelName", source = "modelName")
    @Mapping(target = "modelChannelName", source = "modelChannelName")
    @Mapping(target = "modelCount", expression = "java(models.size())")
    @Mapping(target = "models", source = "models")
    @Mapping(target = "skills", source = "skills")
    @Mapping(target = "toolKeys", source = "toolKeys")
    @Mapping(target = "suggestedQuestions", source = "questions")
    @Mapping(target = "bound", source = "bound")
    @Mapping(target = "compactionConfig", source = "compactionConfig")
    AgentDetailVO toDetailVO(AiAgent agent, Long modelId, String modelName, String modelChannelName,
                             List<AgentModelVO> models, List<AgentSkillVO> skills, List<String> toolKeys,
                             List<String> questions, boolean bound, AgentCompactionConfig compactionConfig);
}
