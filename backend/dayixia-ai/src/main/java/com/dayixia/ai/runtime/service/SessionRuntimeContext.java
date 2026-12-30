package com.dayixia.ai.runtime.service;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.skill.api.model.SkillUseMeta;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 运行时请求作用域上下文：用户、智能体、模型、挂载技能、token、技能使用与截止时间。
 *
 * <p>通过 {@link #open(Context)} 建立并在线程内传播；框架顾问与工具装饰器读取同一作用域。
 */
public final class SessionRuntimeContext {

    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();

    private SessionRuntimeContext() {
    }

    /**
     * 建立当前线程的运行时上下文作用域。
     *
     * @param context 本轮上下文
     * @return 离开作用域时恢复原上下文的句柄
     */
    public static Scope open(Context context) {
        Context previous = CURRENT.get();
        CURRENT.set(context);
        return new Scope(previous);
    }

    /**
     * 取当前运行时上下文；未建立时返回空。
     *
     * @return 当前上下文
     */
    public static Optional<Context> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /**
     * 作用域关闭句柄。
     */
    public static final class Scope implements AutoCloseable {

        private final Context previous;
        private boolean closed;

        private Scope(Context previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /**
     * 一轮运行时请求的上下文数据。
     */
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

        public Long sessionId() {
            return sessionId;
        }

        public Long userId() {
            return userId;
        }

        public Long agentId() {
            return agentId;
        }

        public String agentName() {
            return agentName;
        }

        public Long modelId() {
            return modelId;
        }

        public String modelName() {
            return modelName;
        }

        public List<String> mountedSkillNames() {
            return mountedSkillNames;
        }

        public long deadlineNanos() {
            return deadlineNanos;
        }

        public RuntimeStepCollector collector() {
            return collector;
        }

        public AgentCompactionConfig compactionConfig() {
            return compactionConfig;
        }

        public int completionTokens() {
            return completionTokens;
        }

        public void setCompletionTokens(int completionTokens) {
            this.completionTokens = Math.max(0, completionTokens);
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
