package com.dayixia.ai.tool.support;

import com.dayixia.ai.tool.workspace.Workspace;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 工具上下文键与取值校验。
 *
 * <p>会话态（工作区、挂载技能名、智能体 ID）只由服务端通过 {@link ToolContext} 按调用传入；
 * 取不到即失败关闭，不回退默认目录或空挂载集合。
 */
@Slf4j
public final class ToolContexts {

    /**
     * 会话工作区。
     */
    private static final String WORKSPACE = "agent.workspace";
    /**
     * 已挂载技能名。
     */
    private static final String MOUNTED_SKILLS = "agent.mountedSkills";
    /**
     * 智能体 ID，仅用于日志。
     */
    private static final String AGENT_ID = "agent.id";

    private ToolContexts() {
    }

    /**
     * 构造工具上下文，只允许服务端调用。
     *
     * @param workspace     会话工作区
     * @param mountedSkills 已挂载技能名
     * @param agentId       智能体 ID
     * @return 工具上下文
     */
    public static ToolContext of(Workspace workspace, Collection<String> mountedSkills, Long agentId) {
        Set<String> skills = mountedSkills == null ? Set.of() : new LinkedHashSet<>(mountedSkills);
        return new ToolContext(Map.of(
                WORKSPACE, workspace,
                MOUNTED_SKILLS, Set.copyOf(skills),
                AGENT_ID, agentId == null ? 0L : agentId));
    }

    /**
     * 取会话工作区。
     *
     * @param context 工具上下文
     * @return 会话工作区
     * @throws BusinessException 上下文缺失或类型不符
     */
    public static Workspace workspace(ToolContext context) {
        Object value = valueOf(context, WORKSPACE);
        if (value instanceof Workspace workspace) {
            return workspace;
        }
        log.error("Tool context missing workspace");
        throw new BusinessException(ErrorCode.SYSTEM_BUSY);
    }

    /**
     * 取已挂载技能名。
     *
     * @param context 工具上下文
     * @return 已挂载技能名集合
     * @throws BusinessException 上下文缺失或类型不符
     */
    @SuppressWarnings("unchecked")
    public static Set<String> mountedSkills(ToolContext context) {
        Object value = valueOf(context, MOUNTED_SKILLS);
        if (value instanceof Set<?> skills) {
            return (Set<String>) skills;
        }
        log.error("Tool context missing mounted skills");
        throw new BusinessException(ErrorCode.SYSTEM_BUSY);
    }

    private static Object valueOf(ToolContext context, String key) {
        if (context == null) {
            return null;
        }
        return context.getContext().get(key);
    }
}
