package com.dayixia.ai.runtime.advisor;

import com.dayixia.ai.runtime.api.model.ChatToolCall;
import com.dayixia.ai.runtime.context.SessionRuntimeContext;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;

import java.util.ArrayList;
import java.util.List;

/**
 * 业务工具调用顾问：继承框架工具调用顾问，在钩子中采集步骤、用量、截止校验与超限映射。
 */
public class RuntimeToolCallingAdvisor extends ToolCallingAdvisor {

    public RuntimeToolCallingAdvisor() {
        super(defaultToolCallingManager(), DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER, DEFAULT_ORDER, true);
    }

    private static ToolCallingManager defaultToolCallingManager() {
        return ToolCallingManager.builder().build();
    }

    @Override
    public @NonNull String getName() {
        return getClass().getSimpleName();
    }

    @Override
    protected @NonNull ChatClientRequest doInitializeLoop(@NonNull ChatClientRequest request, @NonNull CallAdvisorChain chain) {
        ensureBeforeDeadline();
        return request;
    }

    @Override
    protected @NonNull ChatClientRequest doBeforeCall(@NonNull ChatClientRequest request, @NonNull CallAdvisorChain chain) {
        ensureBeforeDeadline();
        return request;
    }

    @Override
    protected @NonNull ChatClientResponse doAfterCall(@NonNull ChatClientResponse response, @NonNull CallAdvisorChain chain) {
        checkLimit(response);
        SessionRuntimeContext.Context context = requireContext();
        if (response.chatResponse() != null) {
            ChatResponse chatResponse = response.chatResponse();
            Generation generation = chatResponse.getResult();
            AssistantMessage assistant = generation == null ? null : generation.getOutput();
            if (assistant == null) {
                throw new BusinessException(ErrorCode.AI_CHAT_FAILED);
            }
            String text = assistant.getText() == null ? "" : assistant.getText();
            List<AssistantMessage.ToolCall> toolCalls = assistant.getToolCalls();
            if (toolCalls.isEmpty()) {
                if (text.isBlank()) {
                    throw new BusinessException(ErrorCode.AI_CHAT_FAILED);
                }
                context.collector().addModelOutput(text, List.of(), context.completionTokens());
            } else {
                List<ChatToolCall> stepCalls = new ArrayList<>(toolCalls.size());
                List<String> callIds = new ArrayList<>(toolCalls.size());
                for (AssistantMessage.ToolCall call : toolCalls) {
                    stepCalls.add(new ChatToolCall(call.id(), call.name(), call.arguments()));
                    callIds.add(call.id());
                }
                context.collector().addModelOutput(text, stepCalls, null);
                context.beginToolBatch(callIds);
            }
        }
        ensureBeforeDeadline();
        return response;
    }

    @Override
    protected @NonNull List<Message> doGetNextInstructionsForToolCall(@NonNull ChatClientRequest request,
                                                                      @NonNull ChatClientResponse response,
                                                                      ToolExecutionResult toolExecutionResult) {
        SessionRuntimeContext.Context context = requireContext();
        List<Message> history = toolExecutionResult.conversationHistory();
        if (!history.isEmpty() && history.getLast() instanceof ToolResponseMessage toolResponse) {
            for (ToolResponseMessage.ToolResponse toolResult : toolResponse.getResponses()) {
                SkillUseMeta skillUse = context.skillUse(toolResult.id());
                context.collector().addToolResult(toolResult.id(), toolResult.name(),
                        toolResult.responseData(), skillUse);
            }
        }
        return super.doGetNextInstructionsForToolCall(request, response, toolExecutionResult);
    }

    @Override
    protected @NonNull ChatClientResponse doFinalizeLoop(@NonNull ChatClientResponse response, @NonNull CallAdvisorChain chain) {
        checkLimit(response);
        return super.doFinalizeLoop(response, chain);
    }

    private void checkLimit(ChatClientResponse response) {
        if (response == null || response.chatResponse() == null) {
            return;
        }
        for (Generation generation : response.chatResponse().getResults()) {
            if (ToolCallLimitExceededException.FINISH_REASON
                    .equals(generation.getMetadata().getFinishReason())) {
                throw new BusinessException(ErrorCode.AI_CHAT_TOOL_LIMIT);
            }
        }
    }

    private static void ensureBeforeDeadline() {
        SessionRuntimeContext.Context context = requireContext();
        if (System.nanoTime() > context.deadlineNanos()) {
            throw new BusinessException(ErrorCode.AI_CHAT_FAILED);
        }
    }

    private static SessionRuntimeContext.Context requireContext() {
        return SessionRuntimeContext.current()
                .orElseThrow(() -> new IllegalStateException("Session runtime context is missing"));
    }
}
