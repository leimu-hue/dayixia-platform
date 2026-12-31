package com.dayixia.ai.runtime.advisor;

import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.ai.runtime.client.ChatClientFactory;
import com.dayixia.ai.runtime.client.MeteredChatModel;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.runtime.context.RuntimeStepCollector;
import com.dayixia.ai.runtime.context.SessionRuntimeContext;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.session.advisor.SessionTurnAdvisor;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.ai.session.compaction.TokenCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * 按智能体压缩配置组装轮次顾问、工具调用顾问、会话记忆顾问与用量采集顾问。
 */
@Component
@RequiredArgsConstructor
public class CompactionAdvisorBuilder {

    private final SessionService sessionService;
    private final ChatClientFactory chatClientFactory;
    private final ChatProperties chatProperties;

    /**
     * 组装本轮顾问列表。
     *
     * @param sessionId   平台会话 ID
     * @param config      智能体压缩配置
     * @param modelConfig 模型运行配置
     * @param collector   步骤与用量收集器
     * @param deadlineNanos 本轮截止时间
     * @return 按顺序排列的顾问列表
     */
    public List<Advisor> build(Long sessionId, AgentCompactionConfig config, ModelCallConfig modelConfig,
                               RuntimeStepCollector collector, long deadlineNanos) {
        SessionTurnAdvisor.Builder turn = SessionTurnAdvisor.builder(sessionService)
                .asyncCompaction(false)
                .sessionIdInToolContext(false);
        int threshold = AgentCompactionConfig.effectiveTokenThreshold(config, modelConfig);
        if (threshold > 0 && config != null) {
            CompactionTrigger trigger = TokenCountTrigger.builder().threshold(threshold).build();
            CompactionStrategy strategy = buildStrategy(config, modelConfig, collector, deadlineNanos);
            turn.compactionTrigger(trigger).compactionStrategy(strategy);
        }
        Advisor turnAdvisor = turn.build();
        Advisor toolAdvisor = new RuntimeToolCallingAdvisor();
        Advisor memoryAdvisor = SessionMemoryAdvisor.builder(sessionService).build();
        Advisor usageAdvisor = new RuntimeUsageCaptureAdvisor();
        return List.of(turnAdvisor, toolAdvisor, memoryAdvisor, usageAdvisor);
    }

    private CompactionStrategy buildStrategy(AgentCompactionConfig config, ModelCallConfig modelConfig,
                                             RuntimeStepCollector collector, long deadlineNanos) {
        WindowCompactionStrategy.Builder builder = WindowCompactionStrategy.builder();
        if (config.compactionMode() == CompactionMode.MODEL_SUMMARY) {
            SessionRuntimeContext.Context context = SessionRuntimeContext.current().orElse(null);
            Long modelId = context == null ? 0L : context.modelId();
            String modelName = context == null ? "" : context.modelName();
            long remainingNanos = Math.max(0L, deadlineNanos - System.nanoTime());
            Duration remaining = Duration.ofNanos(remainingNanos);
            if (remaining.isZero() || remaining.isNegative()) {
                remaining = chatProperties.timeout();
            }
            ChatModel baseModel = chatClientFactory.createChatModel(modelConfig, remaining);
            ChatModel metered = new MeteredChatModel(baseModel, collector, modelId, modelName);
            ChatModelSummarizer summarizer = ChatModelSummarizer.builder(metered)
                    .systemPrompt(config.compactionPrompt())
                    .build();
            builder.summarizer(summarizer);
        } else {
            builder.lastEvents(config.windowSize());
        }
        return builder.build();
    }
}
