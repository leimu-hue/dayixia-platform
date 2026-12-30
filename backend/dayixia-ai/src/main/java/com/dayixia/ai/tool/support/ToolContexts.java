package com.dayixia.ai.tool.support;

import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 工具上下文键与取值校验。
 *
 * <p>会话态（项目沙箱、挂载技能名、会话 ID、技能使用记录器）只由服务端通过
 * {@link ToolContext} 按调用传入；取不到即失败关闭，不回退默认目录或空挂载集合。
 */
@Slf4j
public final class ToolContexts {

    /**
     * 项目沙箱。
     */
    private static final String SANDBOX = "agent.sandbox";
    /**
     * 已挂载技能名。
     */
    private static final String MOUNTED_SKILLS = "agent.mountedSkills";
    /**
     * 会话 ID，用于技能冻结。
     */
    private static final String SESSION_ID = "agent.sessionId";
    /**
     * 单次工具调用的技能使用记录器。
     */
    private static final String SKILL_USE_RECORDER = "agent.skillUseRecorder";

    private ToolContexts() {
    }

    /**
     * 构造工具上下文，只允许服务端调用。
     *
     * @param sandbox       项目沙箱
     * @param mountedSkills 已挂载技能名
     * @return 工具上下文
     */
    public static ToolContext of(Sandbox sandbox, Collection<String> mountedSkills) {
        return of(sandbox, mountedSkills, null, new SkillUseRecorder());
    }

    /**
     * 构造工具上下文，只允许服务端调用。
     *
     * @param sandbox       项目沙箱
     * @param mountedSkills 已挂载技能名
     * @param sessionId     会话 ID
     * @param recorder      单次工具调用的技能使用记录器
     * @return 工具上下文
     */
    public static ToolContext of(Sandbox sandbox, Collection<String> mountedSkills,
                                 Long sessionId, SkillUseRecorder recorder) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(SANDBOX, sandbox);
        values.put(MOUNTED_SKILLS, mountedSkills == null ? Set.of() : Set.copyOf(mountedSkills));
        if (sessionId != null) {
            values.put(SESSION_ID, sessionId);
        }
        if (recorder != null) {
            values.put(SKILL_USE_RECORDER, recorder);
        }
        return new ToolContext(values);
    }

    /**
     * 复制工具上下文并替换单次调用技能使用记录器，保留沙箱、技能集合与会话 ID。
     *
     * @param source   原工具上下文
     * @param recorder 本次调用全新的技能使用记录器
     * @return 新的工具上下文
     */
    public static ToolContext copyWithRecorder(ToolContext source, SkillUseRecorder recorder) {
        Map<String, Object> values = new LinkedHashMap<>();
        if (source != null && source.getContext() != null) {
            values.putAll(source.getContext());
        }
        values.remove(SKILL_USE_RECORDER);
        if (recorder != null) {
            values.put(SKILL_USE_RECORDER, recorder);
        }
        return new ToolContext(values);
    }

    /**
     * 取项目沙箱。
     *
     * @param context 工具上下文
     * @return 项目沙箱
     * @throws BusinessException 上下文缺失或类型不符
     */
    public static Sandbox sandbox(ToolContext context) {
        Object value = valueOf(context, SANDBOX);
        if (value instanceof Sandbox sandbox) {
            return sandbox;
        }
        log.error("Tool context missing sandbox");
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

    /**
     * 取会话 ID。
     *
     * @param context 工具上下文
     * @return 会话 ID
     * @throws BusinessException 上下文缺失或不是正整数
     */
    public static Long sessionId(ToolContext context) {
        Object value = valueOf(context, SESSION_ID);
        if (value instanceof Long sessionId && sessionId > 0) {
            return sessionId;
        }
        log.error("Tool context missing session id");
        throw new BusinessException(ErrorCode.SYSTEM_BUSY);
    }

    /**
     * 取技能使用记录器。
     *
     * @param context 工具上下文
     * @return 技能使用记录器
     * @throws BusinessException 上下文缺失或类型不符
     */
    public static SkillUseRecorder skillUseRecorder(ToolContext context) {
        Object value = valueOf(context, SKILL_USE_RECORDER);
        if (value instanceof SkillUseRecorder recorder) {
            return recorder;
        }
        log.error("Tool context missing skill use recorder");
        throw new BusinessException(ErrorCode.SYSTEM_BUSY);
    }

    private static Object valueOf(ToolContext context, String key) {
        if (context == null) {
            return null;
        }
        return context.getContext().get(key);
    }
}
