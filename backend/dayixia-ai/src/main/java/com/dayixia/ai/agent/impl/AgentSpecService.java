package com.dayixia.ai.agent.impl;

import com.dayixia.ai.agent.api.AgentSpecProvider;
import com.dayixia.ai.agent.api.model.AgentSpec;
import com.dayixia.ai.agent.entity.*;
import com.dayixia.ai.agent.mapper.*;
import com.dayixia.ai.agent.support.AgentSuggestedQuestionsCodec;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.model.ModelAvailability;
import com.dayixia.ai.skill.api.SkillCatalog;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 运行时契约实现：按渠道账号或按 ID 实时解析智能体配置。
 *
 * <p>不写快照表，模型与技能配置变更在下次解析生效；解析只读配置与挂载关系，不访问 workspace。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentSpecService implements AgentSpecProvider {

    private final AiAgentMapper agentMapper;
    private final AiAgentModelMapper agentModelMapper;
    private final AiAgentSkillMapper agentSkillMapper;
    private final AiAgentToolMapper agentToolMapper;
    private final AiAgentBindingMapper bindingMapper;
    private final ChannelAccountCatalog channelAccountCatalog;
    private final ModelCatalog modelCatalog;
    private final SkillCatalog skillCatalog;
    private final ToolRegistry toolRegistry;
    private final AgentSuggestedQuestionsCodec questionsCodec;

    @Override
    @Transactional(readOnly = true)
    public AgentSpec resolveByChannelAccountId(Long channelAccountId) {
        if (channelAccountId == null || channelAccountId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "channelAccountId");
        }
        ChannelAccountAvailability availability = channelAccountCatalog.checkAvailable(channelAccountId);
        if (availability == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, channelAccountId);
        }
        if (!availability.available()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE, channelAccountId);
        }
        return resolveBinding(channelAccountId);
    }

    @Override
    @Transactional(readOnly = true)
    public AgentSpec resolve(Long agentId) {
        AiAgent agent = agentId == null ? null : agentMapper.selectActiveById(agentId);
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, agentId);
        }
        if (!agent.isEnabled()) {
            throw new BusinessException(ErrorCode.AGENT_NOT_AVAILABLE, agentId);
        }
        AiAgentModel defaultModel = agentModelMapper.selectDefaultByAgentId(agentId);
        if (defaultModel == null) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, agentId);
        }
        ModelAvailability modelAvailability = modelCatalog.checkAvailable(defaultModel.getModelId());
        if (modelAvailability == null || !modelAvailability.available()) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, defaultModel.getModelId());
        }
        String modelName = modelAvailability.displayName() == null ? "" : modelAvailability.displayName();
        List<String> skillNames = resolveSkillNames(agentId);
        List<String> toolKeys = toolRegistry.findKnown(agentToolMapper.selectActiveByAgentId(agentId).stream()
                .map(AiAgentTool::getToolKey)
                .toList());
        return new AgentSpec(
                agent.getId(),
                agent.getName(),
                agent.getSystemPrompt(),
                defaultModel.getModelId(),
                modelName,
                skillNames,
                toolKeys,
                agent.getWelcomeMessage(),
                questionsCodec.decode(agent.getSuggestedQuestions()),
                List.of());
    }

    private List<String> resolveSkillNames(Long agentId) {
        List<String> mounted = agentSkillMapper.selectActiveByAgentId(agentId).stream()
                .map(AiAgentSkill::getSkillName)
                .filter(name -> name != null && !name.isBlank())
                .toList();
        if (mounted.isEmpty()) {
            return List.of();
        }
        Set<String> enabled = skillCatalog.listEnabled(mounted).stream()
                .map(SkillCatalogItemVO::name)
                .collect(Collectors.toSet());
        List<String> usable = mounted.stream().filter(enabled::contains).toList();
        if (usable.isEmpty()) {
            throw new BusinessException(ErrorCode.AGENT_SKILL_ALL_UNAVAILABLE, agentId);
        }
        if (usable.size() < mounted.size()) {
            log.warn("Agent skill partially unavailable agentId={} mounted={} usable={}", agentId,
                    mounted.size(), usable.size());
        }
        return usable;
    }

    private AgentSpec resolveBinding(Long channelAccountId) {
        List<AiAgentBinding> bindings = bindingMapper.selectActiveByChannelAccountId(channelAccountId);
        if (bindings.isEmpty()) {
            throw new BusinessException(ErrorCode.AGENT_NOT_BOUND, channelAccountId);
        }
        if (bindings.size() > 1) {
            log.warn("Multiple active bindings for channel account accountId={}", channelAccountId);
            throw new BusinessException(ErrorCode.AGENT_BINDING_CONFLICT, channelAccountId);
        }
        return resolve(bindings.getFirst().getAgentId());
    }
}
