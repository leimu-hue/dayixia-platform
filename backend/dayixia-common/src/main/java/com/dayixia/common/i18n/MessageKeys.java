package com.dayixia.common.i18n;

/**
 * 非错误码国际化消息键的唯一定义处。
 *
 * <p>错误码消息键沿用 {@code ErrorCode} 枚举名；其余在代码中显式引用的消息键统一收敛到这里，
 * 业务类不得再直接书写消息键字面量。
 */
public final class MessageKeys {

    public static final String SKILL_REPLAY_UNAVAILABLE = "skill.replay.unavailable";
    public static final String SKILL_INVALIDATED_SKILL_DISABLED = "skill.invalidated.skill_disabled";
    public static final String SKILL_INVALIDATED_SKILL_DELETED = "skill.invalidated.skill_deleted";
    public static final String SKILL_INVALIDATED_AGENT_UNMOUNTED = "skill.invalidated.agent_unmounted";
    public static final String SKILL_INVALIDATED_VERSION_EXPIRED = "skill.invalidated.version_expired";
    public static final String AGENT_MODEL_DELETED = "agent.model.deleted";
    public static final String ADMIN_PROJECT_UNKNOWN_OWNER = "admin.project.unknown_owner";
    public static final String CHANNEL_TYPE_PLATFORM = "channel.type.platform";
    public static final String CHANNEL_TYPE_QQ = "channel.type.qq";
    public static final String MESSAGE_USER_REVIEW_PENDING_TITLE = "message.user.review.pending.title";
    public static final String MESSAGE_USER_REVIEW_PENDING_CONTENT = "message.user.review.pending.content";
    public static final String MESSAGE_USER_APPROVED_TITLE = "message.user.approved.title";
    public static final String MESSAGE_USER_APPROVED_CONTENT = "message.user.approved.content";

    private static final String TOOL_DESCRIPTION_TEMPLATE = "tool.%s.description";
    private static final String TOOL_GROUP_DESCRIPTION_TEMPLATE = "toolgroup.%s.description";

    private MessageKeys() {
    }

    /**
     * 工具说明消息键。
     *
     * @param toolName 工具名
     * @return 消息键
     */
    public static String toolDescription(String toolName) {
        return TOOL_DESCRIPTION_TEMPLATE.formatted(toolName);
    }

    /**
     * 工具组说明消息键。
     *
     * @param group 工具组名
     * @return 消息键
     */
    public static String toolGroupDescription(String group) {
        return TOOL_GROUP_DESCRIPTION_TEMPLATE.formatted(group);
    }
}
