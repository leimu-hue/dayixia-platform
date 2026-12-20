package com.dayixia.ai.runtime.api.enums;

/**
 * 模型上下文历史项类型：运行时与持久消息大类相互独立。
 */
public enum ChatHistoryItemType {
    /**
     * 用户输入。
     */
    USER,
    /**
     * 助手输出。
     */
    ASSISTANT,
    /**
     * 工具结果。
     */
    TOOL,
    /**
     * 上下文快照摘要。
     */
    CONTEXT_SUMMARY,
    /**
     * 系统通知。
     */
    SYSTEM_NOTICE
}
