package com.dayixia.ai.workspace.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dayixia.ai.runtime.api.model.ModelUsage;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.ModelUsageType;
import com.dayixia.ai.workspace.api.enums.TokenUsageSource;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiModelUsageEvent;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiModelUsageEventMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 模型调用用量明细服务：逐次保存模型响应用量并以独立事务提交。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelUsageEventService {

    private final AiModelUsageEventMapper usageMapper;
    private final AiMessageMapper messageMapper;
    private final WorkspaceConverter converter;

    /**
     * 追加一次用户消息对应的模型调用用量明细；同一幂等键重复写入时核对内容。
     *
     * @param sessionId     会话 ID
     * @param userMessageId 触发调用的用户输入消息 ID
     * @param usages        逐次调用用量
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void append(Long sessionId, Long userMessageId, List<ModelUsage> usages) {
        if (usages == null || usages.isEmpty()) {
            return;
        }
        if (sessionId == null || sessionId <= 0 || userMessageId == null || userMessageId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "usage");
        }
        AiMessage userMessage = messageMapper.selectById(userMessageId);
        if (userMessage == null || userMessage.getMessageType() != MessageType.USER_INPUT
                || !sessionId.equals(userMessage.getSessionId())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "userMessageId");
        }
        for (ModelUsage usage : usages) {
            if (usage == null) {
                continue;
            }
            if (usage.callNo() == null || usage.callNo() <= 0) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "callNo");
            }
            ModelUsageType usageType = parseUsageType(usage.usageType());
            TokenUsageSource source = parseSource(usage.source());
            long prompt = Math.max(0L, usage.promptTokens());
            long completion = Math.max(0L, usage.completionTokens());
            Long modelId = usage.modelId() == null ? 0L : usage.modelId();
            String modelName = usage.modelName() == null ? "" : usage.modelName();
            AiModelUsageEvent existing = findExisting(userMessageId, usage.callNo());
            if (existing != null) {
                assertSame(existing, sessionId, usageType, modelId, modelName, prompt, completion, source);
                continue;
            }
            AiModelUsageEvent event = converter.newUsageEvent(sessionId, userMessageId, usage.callNo(), usageType,
                    modelId, modelName, prompt, completion, source);
            try {
                usageMapper.insert(event);
            } catch (DuplicateKeyException e) {
                AiModelUsageEvent concurrent = findExisting(userMessageId, usage.callNo());
                if (concurrent == null) {
                    throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
                }
                assertSame(concurrent, sessionId, usageType, modelId, modelName, prompt, completion, source);
            }
        }
    }

    private AiModelUsageEvent findExisting(Long userMessageId, Integer callNo) {
        return usageMapper.selectOne(new LambdaQueryWrapper<AiModelUsageEvent>()
                .eq(AiModelUsageEvent::getUserMessageId, userMessageId)
                .eq(AiModelUsageEvent::getCallNo, callNo)
                .last("LIMIT 1"));
    }

    private void assertSame(AiModelUsageEvent existing, Long sessionId, ModelUsageType usageType,
                            Long modelId, String modelName, long prompt, long completion,
                            TokenUsageSource source) {
        boolean same = Objects.equals(existing.getSessionId(), sessionId)
                && existing.getUsageType() == usageType
                && Objects.equals(existing.getModelId(), modelId)
                && Objects.equals(existing.getModelName(), modelName)
                && Objects.equals(existing.getPromptTokenCount(), prompt)
                && Objects.equals(existing.getCompletionTokenCount(), completion)
                && existing.getUsageSource() == source;
        if (!same) {
            log.error("Model usage idempotency conflict userMessageId={} callNo={}",
                    existing.getUserMessageId(), existing.getCallNo());
            throw new BusinessException(ErrorCode.DATA_CONFLICT);
        }
    }

    private static ModelUsageType parseUsageType(String code) {
        if (code == null || code.isBlank()) {
            return ModelUsageType.CHAT;
        }
        ModelUsageType parsed = ModelUsageType.ofCode(code.trim());
        if (parsed == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "usageType");
        }
        return parsed;
    }

    private static TokenUsageSource parseSource(String code) {
        if (code == null || code.isBlank()) {
            return TokenUsageSource.UNAVAILABLE;
        }
        TokenUsageSource parsed = TokenUsageSource.ofCode(code.trim());
        if (parsed == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "usageSource");
        }
        return parsed;
    }
}
