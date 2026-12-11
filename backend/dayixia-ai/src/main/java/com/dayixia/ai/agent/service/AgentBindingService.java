package com.dayixia.ai.agent.service;

import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.ai.agent.entity.AiAgentBinding;
import com.dayixia.ai.agent.entity.AiAgentModel;
import com.dayixia.ai.agent.mapper.AiAgentBindingMapper;
import com.dayixia.ai.agent.mapper.AiAgentMapper;
import com.dayixia.ai.agent.mapper.AiAgentModelMapper;
import com.dayixia.ai.channel.api.ChannelAccountBindingCommand;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.entity.AiChannel;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.ai.modelconfig.mapper.AiChannelMapper;
import com.dayixia.ai.modelconfig.mapper.AiModelMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 渠道账号绑定命令实现：渠道管理页发起绑定 / 解绑，智能体模块完成校验与落库。
 *
 * <p>加锁顺序固定为「智能体 → 渠道账号 → 模型」；已有其他绑定在同一事务内逻辑删除后替换。
 * 一个渠道账号当前最多一行有效绑定，数据库唯一约束兜底异常写入。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentBindingService implements ChannelAccountBindingCommand {

    private final AiAgentMapper agentMapper;
    private final AiAgentModelMapper agentModelMapper;
    private final AiAgentBindingMapper bindingMapper;
    private final AiModelMapper modelMapper;
    private final AiChannelMapper modelChannelMapper;
    private final ChannelAccountCatalog channelAccountCatalog;

    @Override
    @Transactional
    public void bind(Long channelAccountId, Long agentId) {
        if (channelAccountId == null || agentId == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, channelAccountId == null ? "channelAccountId" : "agentId");
        }
        agentMapper.lockById(agentId);
        AiAgent agent = agentMapper.selectActiveById(agentId);
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, agentId);
        }
        if (!agent.isEnabled()) {
            throw new BusinessException(ErrorCode.AGENT_NOT_AVAILABLE, agentId);
        }
        channelAccountCatalog.lockForReference(channelAccountId);
        ChannelAccountAvailability availability = channelAccountCatalog.checkAvailable(channelAccountId);
        if (availability == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, channelAccountId);
        }
        if (!availability.available()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE, channelAccountId);
        }
        AiAgentModel defaultModel = agentModelMapper.selectDefaultByAgentId(agentId);
        if (defaultModel == null) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, agentId);
        }
        assertModelAvailable(defaultModel.getModelId());

        AiAgentBinding existing = currentBinding(channelAccountId);
        if (existing != null && existing.getAgentId().equals(agentId)) {
            log.info("Channel account already bound accountId={} agentId={}", channelAccountId, agentId);
            return;
        }
        try {
            if (existing != null) {
                bindingMapper.logicalDeleteByChannelAccountId(channelAccountId);
            }
            AiAgentBinding binding = new AiAgentBinding();
            binding.setAgentId(agentId);
            binding.setChannelAccountId(channelAccountId);
            bindingMapper.insert(binding);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.AGENT_BINDING_CONFLICT, e);
        }
        log.info("Channel account bound accountId={} agentId={}", channelAccountId, agentId);
    }

    @Override
    @Transactional
    public void unbind(Long channelAccountId) {
        if (channelAccountId == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "channelAccountId");
        }
        channelAccountCatalog.lockForReference(channelAccountId);
        if (channelAccountCatalog.checkAvailable(channelAccountId) == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, channelAccountId);
        }
        bindingMapper.logicalDeleteByChannelAccountId(channelAccountId);
        log.info("Channel account unbound accountId={}", channelAccountId);
    }

    private AiAgentBinding currentBinding(Long channelAccountId) {
        List<AiAgentBinding> bindings = bindingMapper.selectActiveByChannelAccountId(channelAccountId);
        if (bindings.isEmpty()) {
            return null;
        }
        if (bindings.size() > 1) {
            throw new BusinessException(ErrorCode.AGENT_BINDING_CONFLICT, channelAccountId);
        }
        return bindings.get(0);
    }

    private void assertModelAvailable(Long modelId) {
        if (modelId == null) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE);
        }
        modelMapper.lockById(modelId);
        AiModel model = modelMapper.selectById(modelId);
        if (model == null || !model.isEnabled() || !Modality.containsText(model.getOutputModalities())) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, modelId);
        }
        AiChannel channel = modelChannelMapper.selectById(model.getChannelId());
        if (channel == null || !channel.isEnabled()) {
            throw new BusinessException(ErrorCode.AGENT_MODEL_UNAVAILABLE, modelId);
        }
    }
}
