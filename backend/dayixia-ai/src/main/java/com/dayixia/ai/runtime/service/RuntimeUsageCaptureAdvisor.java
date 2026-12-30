package com.dayixia.ai.runtime.service;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

/**
 * 用量采集顾问：位于会话记忆顾问内侧，在模型响应后、会话记忆持久化前记录 token。
 */
public class RuntimeUsageCaptureAdvisor implements CallAdvisor {

    /**
     * 高于会话记忆顾问（默认 1000），保证在记忆持久化之前执行。
     */
    public static final int DEFAULT_ORDER = 1100;

    @Override
    public String getName() {
        return getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return DEFAULT_ORDER;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ChatClientResponse response = chain.nextCall(request);
        if (response == null) {
            return null;
        }
        ChatResponse chatResponse = response.chatResponse();
        SessionRuntimeContext.Context context = SessionRuntimeContext.current().orElse(null);
        if (chatResponse != null && context != null) {
            long prompt = 0L;
            long completion = 0L;
            Usage usage = chatResponse.getMetadata() == null ? null : chatResponse.getMetadata().getUsage();
            if (usage != null) {
                Integer promptTokens = usage.getPromptTokens();
                Integer completionTokens = usage.getCompletionTokens();
                prompt = promptTokens == null ? 0L : Math.max(0L, promptTokens);
                completion = completionTokens == null ? 0L : Math.max(0L, completionTokens);
            }
            context.collector().recordChatUsage(context.modelId(), context.modelName(), prompt, completion);
            context.setCompletionTokens((int) Math.min(Integer.MAX_VALUE, completion));
        }
        return response;
    }
}
