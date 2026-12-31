package com.dayixia.ai.runtime.client;

import com.dayixia.ai.runtime.context.RuntimeStepCollector;
import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * 包装压缩摘要模型调用，采集上下文压缩用途用量。
 */
public final class MeteredChatModel implements ChatModel {

    private final ChatModel delegate;
    private final RuntimeStepCollector collector;
    private final Long modelId;
    private final String modelName;

    public MeteredChatModel(ChatModel delegate, RuntimeStepCollector collector, Long modelId, String modelName) {
        this.delegate = delegate;
        this.collector = collector;
        this.modelId = modelId == null ? 0L : modelId;
        this.modelName = modelName == null ? "" : modelName;
    }

    @Override
    public @NonNull ChatResponse call(@NonNull Prompt prompt) {
        ChatResponse response = delegate.call(prompt);
        Usage usage = response.getMetadata().getUsage();
        Integer promptValue = usage.getPromptTokens();
        Integer completionValue = usage.getCompletionTokens();
        long promptTokens = Math.max(0L, promptValue);
        long completionTokens = Math.max(0L, completionValue);
        collector.recordCompactionUsage(modelId, modelName, promptTokens, completionTokens);
        return response;
    }
}
