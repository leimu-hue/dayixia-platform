package com.dayixia.ai.runtime.service;

import com.dayixia.ai.runtime.api.model.ChatStep;
import com.dayixia.ai.runtime.api.model.ChatToolCall;
import com.dayixia.ai.runtime.api.model.ModelUsage;
import com.dayixia.ai.skill.api.model.SkillUseMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 单轮对话步骤、用量与压缩调用用量收集器。
 */
public final class RuntimeStepCollector {

    private static final String USAGE_TYPE_CHAT = "CHAT";
    private static final String USAGE_TYPE_COMPACTION = "CONTEXT_COMPACTION";
    private static final String SOURCE_REPORTED = "REPORTED";

    private final List<ChatStep> steps = new ArrayList<>();
    private final List<ModelUsage> usages = new ArrayList<>();
    private final AtomicInteger callSequence = new AtomicInteger();

    /**
     * 分配下一个模型调用序号。
     *
     * @return 从 1 开始的调用序号
     */
    public int nextCallNo() {
        return callSequence.incrementAndGet();
    }

    /**
     * 记录普通模型输出步骤。
     *
     * @param content    输出文本
     * @param toolCalls  工具调用列表
     * @param tokenCount completion token 数，可为 null
     */
    public void addModelOutput(String content, List<ChatToolCall> toolCalls, Integer tokenCount) {
        synchronized (steps) {
            steps.add(ChatStep.modelOutput(content, toolCalls, tokenCount));
        }
    }

    /**
     * 记录工具结果步骤。
     *
     * @param toolCallId 工具调用 ID
     * @param toolName   工具名
     * @param content    工具结果正文
     * @param skillUse   技能使用元信息，可为 null
     */
    public void addToolResult(String toolCallId, String toolName, String content, SkillUseMeta skillUse) {
        synchronized (steps) {
            steps.add(ChatStep.toolResult(toolCallId, toolName, content, skillUse));
        }
    }

    /**
     * 记录普通对话模型调用用量。
     *
     * @param modelId          模型 ID
     * @param modelName        模型名称
     * @param promptTokens     prompt token 数
     * @param completionTokens completion token 数
     * @return 记录的用量
     */
    public ModelUsage recordChatUsage(Long modelId, String modelName, long promptTokens, long completionTokens) {
        return recordUsage(USAGE_TYPE_CHAT, modelId, modelName, promptTokens, completionTokens);
    }

    /**
     * 记录上下文压缩模型调用用量。
     *
     * @param modelId          模型 ID
     * @param modelName        模型名称
     * @param promptTokens     prompt token 数
     * @param completionTokens completion token 数
     * @return 记录的用量
     */
    public ModelUsage recordCompactionUsage(Long modelId, String modelName, long promptTokens,
                                            long completionTokens) {
        return recordUsage(USAGE_TYPE_COMPACTION, modelId, modelName, promptTokens, completionTokens);
    }

    private ModelUsage recordUsage(String usageType, Long modelId, String modelName,
                                   long promptTokens, long completionTokens) {
        ModelUsage usage = new ModelUsage(
                nextCallNo(),
                usageType,
                modelId == null ? 0L : modelId,
                modelName == null ? "" : modelName,
                Math.max(0L, promptTokens),
                Math.max(0L, completionTokens),
                SOURCE_REPORTED);
        synchronized (usages) {
            usages.add(usage);
        }
        return usage;
    }

    /**
     * 已采集步骤。
     *
     * @return 步骤列表快照
     */
    public List<ChatStep> steps() {
        synchronized (steps) {
            return List.copyOf(steps);
        }
    }

    /**
     * 已采集用量。
     *
     * @return 用量列表快照
     */
    public List<ModelUsage> usages() {
        synchronized (usages) {
            return List.copyOf(usages);
        }
    }
}
