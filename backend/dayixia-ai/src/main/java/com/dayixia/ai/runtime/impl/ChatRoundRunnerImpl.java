package com.dayixia.ai.runtime.impl;

import com.dayixia.ai.modelconfig.api.ModelCatalog;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.runtime.api.ChatRoundRunner;
import com.dayixia.ai.runtime.api.exception.ChatRoundExecutionException;
import com.dayixia.ai.runtime.api.model.ChatRoundRequest;
import com.dayixia.ai.runtime.api.model.ChatRoundResult;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.runtime.client.ChatClientFactory;
import com.dayixia.ai.runtime.advisor.CompactionAdvisorBuilder;
import com.dayixia.ai.runtime.context.RuntimeStepCollector;
import com.dayixia.ai.runtime.context.SessionRuntimeContext;
import com.dayixia.ai.runtime.prompt.SystemPromptBuilder;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 一轮对话运行时协调器：装配系统提示词、顾问链与工具，建立会话运行时上下文并执行模型调用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatRoundRunnerImpl implements ChatRoundRunner {

    private final ModelCatalog modelCatalog;
    private final ChatClientFactory chatClientFactory;
    private final SystemPromptBuilder systemPromptBuilder;
    private final CompactionAdvisorBuilder compactionAdvisorBuilder;
    private final SandboxResolver sandboxResolver;
    private final ToolRegistry toolRegistry;
    private final ChatProperties chatProperties;

    @Override
    public ChatRoundResult run(ChatRoundRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "request");
        }
        long deadlineNanos = System.nanoTime() + chatProperties.timeout().toNanos();
        ModelCallConfig callConfig = modelCatalog.findCallConfig(request.modelId());
        if (callConfig == null) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        RuntimeStepCollector collector = new RuntimeStepCollector();
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(
                request.sessionId(),
                request.ownerUserId(),
                request.agentId(),
                request.agentName(),
                request.modelId(),
                request.modelName(),
                request.skillNames(),
                deadlineNanos,
                collector,
                request.compactionConfig());
        context.setClientMessageId(request.clientMessageId());
        try {
            return SessionRuntimeContext.call(context, () -> {
                Sandbox sandbox = sandboxResolver.resolve(request.ownerUserId(), request.projectId());
                String systemPrompt = systemPromptBuilder.build(request);
                List<Advisor> advisors = compactionAdvisorBuilder.build(request.sessionId(),
                        request.compactionConfig(), callConfig, collector, deadlineNanos);
                Duration remaining = Duration.ofNanos(Math.max(0L, deadlineNanos - System.nanoTime()));
                ChatClient chatClient = chatClientFactory.create(callConfig, remaining, advisors);
                Map<String, ToolCallback> callbacks = toolRegistry.toolCallbacks(request.toolKeys());
                ChatClient.ChatClientRequestSpec spec = chatClient.prompt()
                        .system(systemPrompt)
                        .user(request.content());
                if (!callbacks.isEmpty()) {
                    spec.tools(callbacks.values().toArray(Object[]::new));
                }
                spec.toolContext(ToolContexts.of(sandbox, request.skillNames(), request.sessionId(), null).getContext());
                if (request.sessionId() != null) {
                    spec.advisors(advisorsSpec -> advisorsSpec.param(
                            SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY, String.valueOf(request.sessionId())));
                }
                spec.call().chatResponse();
                return new ChatRoundResult(context.userMessageId(), collector.steps(), collector.usages());
            });
        } catch (ChatRoundExecutionException e) {
            throw e;
        } catch (BusinessException e) {
            ErrorCode code = e.getErrorCode();
            BusinessException error = code == ErrorCode.AI_CHAT_TOOL_LIMIT
                    || code == ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED
                    ? e : new BusinessException(ErrorCode.AI_CHAT_FAILED, e);
            throw new ChatRoundExecutionException(error, collector.usages(), context.userMessageId());
        } catch (RuntimeException e) {
            log.warn("Chat runtime failed sessionId={} agentId={}", request.sessionId(), request.agentId(), e);
            throw new ChatRoundExecutionException(new BusinessException(ErrorCode.AI_CHAT_FAILED, e),
                    collector.usages(), context.userMessageId());
        }
    }
}
