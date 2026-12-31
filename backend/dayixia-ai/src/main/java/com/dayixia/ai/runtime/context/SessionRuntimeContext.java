package com.dayixia.ai.runtime.context;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import lombok.Getter;
import lombok.experimental.Accessors;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 运行时请求作用域上下文：用户、智能体、模型、挂载技能、token、技能使用与截止时间。
 *
 * <p>通过 {@link #call(Context, Supplier)} 或 {@link #run(Context, Runnable)} 绑定到当前作用域；
 * 绑定不可变，离开作用域自动恢复。框架顾问与工具装饰器读取同一作用域。
 */
public final class SessionRuntimeContext {

    private static final ScopedValue<Context> CURRENT = ScopedValue.newInstance();

    private SessionRuntimeContext() {
    }

    /**
     * 在绑定运行时上下文的作用域内执行并返回结果。
     *
     * @param context 本轮上下文
     * @param action  作用域内执行的动作
     * @param <T>     返回值类型
     * @return 动作返回值
     */
    public static <T> T call(Context context, Supplier<T> action) {
        return ScopedValue.where(CURRENT, context).call(action::get);
    }

    /**
     * 在绑定运行时上下文的作用域内执行动作。
     *
     * @param context 本轮上下文
     * @param action  作用域内执行的动作
     */
    public static void run(Context context, Runnable action) {
        ScopedValue.where(CURRENT, context).run(action);
    }

    /**
     * 取当前运行时上下文；未建立时返回空。
     *
     * @return 当前上下文
     */
    public static Optional<Context> current() {
        return CURRENT.isBound() ? Optional.of(CURRENT.get()) : Optional.empty();
    }

    /**
     * 一轮运行时请求的上下文数据。
     */
    @Getter
    @Accessors(fluent = true)
    public static final class Context {

        private final Long sessionId;
        private final Long userId;
        private final Long agentId;
        private final String agentName;
        private final Long modelId;
        private final String modelName;
        private final List<String> mountedSkillNames;
        private final long deadlineNanos;
        private final RuntimeStepCollector collector;
        private final AgentCompactionConfig compactionConfig;
        private final Deque<String> pendingToolCallIds = new ArrayDeque<>();
        private final Map<String, SkillUseMeta> skillUses = new ConcurrentHashMap<>();
        private volatile int completionTokens;
        private String clientMessageId = "";
        private volatile Long userMessageId;

        public Context(Long sessionId, Long userId, Long agentId, String agentName, Long modelId,
                       String modelName, List<String> mountedSkillNames, long deadlineNanos,
                       RuntimeStepCollector collector, AgentCompactionConfig compactionConfig) {
            this.sessionId = sessionId;
            this.userId = userId;
            this.agentId = agentId == null ? 0L : agentId;
            this.agentName = agentName == null ? "" : agentName;
            this.modelId = modelId == null ? 0L : modelId;
            this.modelName = modelName == null ? "" : modelName;
            this.mountedSkillNames = mountedSkillNames == null ? List.of() : List.copyOf(mountedSkillNames);
            this.deadlineNanos = deadlineNanos;
            this.collector = collector;
            this.compactionConfig = compactionConfig;
        }

        public void setCompletionTokens(int completionTokens) {
            this.completionTokens = Math.max(0, completionTokens);
        }

        /**
         * 写入本轮用户输入幂等键，供会话顾问落库用户消息时使用。
         *
         * @param clientMessageId 幂等键
         */
        public void setClientMessageId(String clientMessageId) {
            this.clientMessageId = clientMessageId == null ? "" : clientMessageId;
        }

        /**
         * 写入会话顾问已落库的用户输入消息 ID。
         *
         * @param userMessageId 用户输入消息 ID
         */
        public void setUserMessageId(Long userMessageId) {
            this.userMessageId = userMessageId;
        }

        /**
         * 开始一轮工具调用批次，登记按顺序排列的工具调用 ID。
         *
         * @param toolCallIds 助手消息中的工具调用 ID
         */
        public synchronized void beginToolBatch(List<String> toolCallIds) {
            pendingToolCallIds.clear();
            if (toolCallIds != null) {
                for (String id : toolCallIds) {
                    if (id != null && !id.isBlank()) {
                        pendingToolCallIds.addLast(id);
                    }
                }
            }
        }

        /**
         * 取下一个工具调用 ID。
         *
         * @return 调用 ID；批次耗尽返回 null
         */
        public synchronized String claimNextToolCallId() {
            return pendingToolCallIds.pollFirst();
        }

        /**
         * 登记技能使用元信息。
         *
         * @param toolCallId 工具调用 ID
         * @param meta       技能使用元信息
         */
        public void registerSkillUse(String toolCallId, SkillUseMeta meta) {
            if (toolCallId != null && meta != null) {
                skillUses.put(toolCallId, meta);
            }
        }

        /**
         * 按工具调用 ID 读取技能使用元信息。
         *
         * @param toolCallId 工具调用 ID
         * @return 技能使用元信息，不存在返回 null
         */
        public SkillUseMeta skillUse(String toolCallId) {
            return toolCallId == null ? null : skillUses.get(toolCallId);
        }
    }
}
