package com.dayixia.ai.tool.skill;

import com.dayixia.ai.tool.annotations.ToolGroup;
import com.dayixia.ai.tool.support.SkillUseRecorder;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.support.ToolErrors;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.model.SkillLoadResult;
import com.dayixia.ai.workspace.api.model.SkillResourceResult;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 技能工具：无状态单例，挂载集合与会话标识由服务端经 {@link ToolContext} 按调用传入。
 *
 * <p>工具只读，不写库、不发外部请求；未挂载技能直接拒绝，不进入服务层。
 */
@Slf4j
@Component
@ToolGroup("skill")
@RequiredArgsConstructor
public class SkillTools {

    private final SessionSkillCatalog catalog;

    private static String unmounted(String name) {
        return "Error: skill \"" + name + "\" is not mounted for this agent";
    }

    private static String errorOf(String name, ErrorCode errorCode) {
        return switch (errorCode) {
            case SKILL_NOT_FOUND -> "Error: skill \"" + name + "\" is unknown or no longer available";
            case SKILL_NOT_AVAILABLE -> "Error: skill \"" + name + "\" is not enabled";
            case SYSTEM_BUSY -> ToolErrors.of(ErrorCode.SYSTEM_BUSY);
            default -> "Error: " + errorCode.name();
        };
    }

    /**
     * 加载已挂载技能的完整指令。
     *
     * @param name    技能的 kebab-case 名称
     * @param context 工具上下文（挂载集合由服务端注入）
     * @return {@code <skill_content>} 文本或稳定的英文错误说明
     */
    @Tool(name = "skill", description = "Load the full instructions of a skill mounted to this agent, "
            + "by its kebab-case name.")
    public String skill(
            @ToolParam(description = "Skill name in kebab-case") String name,
            ToolContext context) {
        return ToolRunner.run("skill", () -> {
            Set<String> mounted = ToolContexts.mountedSkills(context);
            if (name == null || !mounted.contains(name)) {
                log.warn("Skill tool rejected unmounted skill name={}", name);
                return unmounted(name);
            }
            Long sessionId = ToolContexts.sessionId(context);
            SkillUseRecorder recorder = ToolContexts.skillUseRecorder(context);
            try {
                SkillLoadResult result = catalog.loadForSession(sessionId, name, mounted);
                SkillUseMeta usage = result.usage();
                if (usage != null) {
                    recorder.record(usage);
                }
                return result.rendered();
            } catch (BusinessException e) {
                log.warn("Skill tool failed name={} errorCode={}", name, e.getErrorCode());
                return errorOf(name, e.getErrorCode());
            }
        });
    }

    /**
     * 读取已挂载技能附带的文本资源。
     *
     * @param name    技能的 kebab-case 名称
     * @param path    资源清单中的精确路径
     * @param context 工具上下文（挂载集合由服务端注入）
     * @return 资源文本或稳定的英文错误说明
     */
    @Tool(name = "skill_resource", description = "Read a text resource referenced by a mounted skill. "
            + "Use the exact path listed in the skill resource block.")
    public String skillResource(
            @ToolParam(description = "Skill name in kebab-case") String name,
            @ToolParam(description = "Exact resource path listed in the skill resource block") String path,
            ToolContext context) {
        return ToolRunner.run("skill_resource", () -> {
            Set<String> mounted = ToolContexts.mountedSkills(context);
            if (name == null || !mounted.contains(name)) {
                log.warn("Skill resource tool rejected unmounted skill name={}", name);
                return unmounted(name);
            }
            Long sessionId = ToolContexts.sessionId(context);
            SkillUseRecorder recorder = ToolContexts.skillUseRecorder(context);
            try {
                SkillResourceResult result = catalog.readResourceForSession(sessionId, name, path, mounted);
                SkillUseMeta usage = result.usage();
                if (usage != null) {
                    recorder.record(usage);
                }
                return result.content();
            } catch (BusinessException e) {
                log.warn("Skill resource tool failed name={} path={} errorCode={}", name, path, e.getErrorCode());
                if (e.getErrorCode() == ErrorCode.SKILL_NOT_FOUND) {
                    return "Error: resource \"" + path + "\" is not available for skill \"" + name + "\"";
                }
                return errorOf(name, e.getErrorCode());
            }
        });
    }
}
