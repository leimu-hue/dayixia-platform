package com.dayixia.ai.runtime.impl;

import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.runtime.api.ChatRoundRunner;
import com.dayixia.ai.runtime.api.exception.ChatRoundExecutionException;
import com.dayixia.ai.runtime.api.model.*;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.runtime.service.ChatClientFactory;
import com.dayixia.ai.runtime.service.HistoryConverter;
import com.dayixia.ai.runtime.service.ToolLoopExecutor;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 一轮对话运行时实现：解析模型与沙箱、组装系统提示与历史、驱动手动工具循环。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatRoundRunnerImpl implements ChatRoundRunner {

    private final ModelCatalog modelCatalog;
    private final ChatClientFactory chatClientFactory;
    private final SessionSkillCatalog sessionSkillCatalog;
    private final SandboxResolver sandboxResolver;
    private final ToolLoopExecutor toolLoopExecutor;
    private final HistoryConverter historyConverter;
    private final ChatProperties chatProperties;

    @Override
    public ChatRoundResult run(ChatRoundRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "request");
        }
        Duration timeout = chatProperties.timeout() == null ? Duration.ofSeconds(120) : chatProperties.timeout();
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        ModelCallConfig callConfig = modelCatalog.findCallConfig(request.modelId());
        if (callConfig == null) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        Duration remaining = Duration.ofNanos(Math.max(0L, deadlineNanos - System.nanoTime()));
        ChatClient chatClient = chatClientFactory.create(callConfig, remaining);
        Sandbox sandbox = sandboxResolver.resolve(request.ownerUserId(), request.projectId());
        String systemPrompt = buildSystemPrompt(request);
        List<Message> messages = new ArrayList<>();
        if (!systemPrompt.isBlank()) {
            messages.add(new SystemMessage(systemPrompt));
        }
        messages.addAll(historyConverter.convert(request.history()));
        messages.add(new UserMessage(request.content()));
        try {
            return toolLoopExecutor.execute(request, chatClient, sandbox, messages, deadlineNanos);
        } catch (ChatRoundExecutionException e) {
            throw e;
        } catch (BusinessException e) {
            throw new ChatRoundExecutionException(e, List.of());
        } catch (RuntimeException e) {
            log.warn("Chat runtime failed sessionId={} agentId={}", request.sessionId(), request.agentId(), e);
            throw new ChatRoundExecutionException(new BusinessException(ErrorCode.AI_CHAT_FAILED, e), List.of());
        }
    }

    private String buildSystemPrompt(ChatRoundRequest request) {
        String base = request.systemPrompt() == null ? "" : request.systemPrompt();
        String catalog = "";
        if (request.sessionId() != null && !request.skillNames().isEmpty()) {
            catalog = sessionSkillCatalog.renderCatalog(request.sessionId(), request.skillNames());
            if (catalog == null) {
                catalog = "";
            }
        }
        if (catalog.isBlank()) {
            return base;
        }
        if (base.isBlank()) {
            return catalog;
        }
        return base + "\n\n" + catalog;
    }
}
