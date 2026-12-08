package com.dayixia.ai.skill.tool;

import com.dayixia.ai.skill.service.SkillCatalogService;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;

import java.util.Set;

/**
 * 技能工具：按当前智能体的挂载集合构造，不是 Spring 单例。
 *
 * <p>智能体模块用 {@code new SkillTools(catalogService, mountedNames)} 构造后交给
 * {@code MethodToolCallbackProvider}；本模块不注册全局工具，避免未挂载技能的会话拿到工具。
 * 工具只读，不写库、不发外部请求。
 */
@Slf4j
public class SkillTools {

    private final SkillCatalogService catalogService;
    private final Set<String> mountedSkillNames;

    public SkillTools(SkillCatalogService catalogService, Set<String> mountedSkillNames) {
        this.catalogService = catalogService;
        this.mountedSkillNames = mountedSkillNames == null ? Set.of() : Set.copyOf(mountedSkillNames);
    }

    private static String errorOf(String name, ErrorCode errorCode) {
        return switch (errorCode) {
            case SKILL_NOT_FOUND -> "Error: skill \"" + name + "\" is unknown or no longer available";
            case SKILL_NOT_AVAILABLE -> "Error: skill \"" + name + "\" is not enabled";
            default -> "Error: " + errorCode.name();
        };
    }

    /**
     * 加载已挂载技能的完整指令。
     *
     * @param name 技能的 kebab-case 名称
     * @return {@code <skill_content>} 文本或稳定的英文错误说明
     */
    @Tool(name = "skill", description = "Load the full instructions of a skill mounted to this agent, "
            + "by its kebab-case name.")
    public String skill(String name) {
        if (!mountedSkillNames.contains(name)) {
            log.warn("Skill tool rejected unmounted skill name={}", name);
            return "Error: skill \"" + name + "\" is not mounted for this agent";
        }
        try {
            return catalogService.renderForNames(java.util.List.of(name), mountedSkillNames);
        } catch (BusinessException e) {
            log.warn("Skill tool failed name={} errorCode={}", name, e.getErrorCode());
            return errorOf(name, e.getErrorCode());
        }
    }

    /**
     * 读取已挂载技能附带的文本资源。
     *
     * @param name 技能的 kebab-case 名称
     * @param path 资源清单中的精确路径
     * @return 资源文本或稳定的英文错误说明
     */
    @Tool(name = "skill_resource", description = "Read a text resource referenced by a mounted skill. "
            + "Use the exact path listed in the skill resource block.")
    public String skillResource(String name, String path) {
        if (!mountedSkillNames.contains(name)) {
            log.warn("Skill resource tool rejected unmounted skill name={}", name);
            return "Error: skill \"" + name + "\" is not mounted for this agent";
        }
        try {
            return catalogService.readResource(name, path, mountedSkillNames);
        } catch (BusinessException e) {
            log.warn("Skill resource tool failed name={} path={} errorCode={}", name, path, e.getErrorCode());
            if (e.getErrorCode() == ErrorCode.SKILL_NOT_FOUND) {
                return "Error: resource \"" + path + "\" is not available for skill \"" + name + "\"";
            }
            return errorOf(name, e.getErrorCode());
        }
    }
}
