package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.config.SkillCatalogProperties;
import com.dayixia.ai.skill.domain.SkillDefinition;
import com.dayixia.ai.skill.entity.AiSkillFile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 技能文本渲染：目录（名称 + 截断描述）与 {@code <skill_content>} 指令块。
 *
 * <p>只产出文本，不负责投递：目录必须由对话层作为 system 消息追加在已有 system 段落之后，
 * 渲染器已自带 {@code <system-reminder>} 信封，调用方原样追加即可。
 */
@Component
@RequiredArgsConstructor
public class SkillContentRenderer {

    /**
     * 截断占位符。
     */
    private static final String ELLIPSIS = "…";

    private final SkillCatalogProperties properties;

    private static String truncate(String value, int maxLength) {
        if (value.codePointCount(0, value.length()) <= maxLength) {
            return value;
        }
        int end = value.offsetByCodePoints(0, maxLength - 1);
        return value.substring(0, end) + ELLIPSIS;
    }

    /**
     * 渲染技能目录。
     *
     * @param items 目录条目
     * @return 目录文本；空列表返回空串（不注入空目录）
     */
    public String renderCatalog(List<SkillCatalogItemVO> items) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        builder.append("<system-reminder>\n")
                .append("A skill is a reusable set of task-specific instructions. ")
                .append("The following skills are available in this session:\n\n")
                .append("<available_skills>\n");
        for (SkillCatalogItemVO item : items) {
            builder.append("- `").append(escapeXml(item.name())).append("`: ")
                    .append(escapeXml(normalizeDescription(item.description()))).append('\n');
        }
        builder.append("</available_skills>\n\n")
                .append("If the user names a skill, or the task clearly matches a skill's description, ")
                .append("call the `skill` tool with the exact skill name before taking task actions. ")
                .append("Load all applicable skills, then follow their full instructions. ")
                .append("This catalog contains summaries only; do not infer or follow a skill's instructions ")
                .append("until it has been loaded.\n")
                .append("A user may also invoke a skill directly; its <skill_content> block then appears ")
                .append("in this conversation. Follow it, and do not call the `skill` tool again for that skill.\n")
                .append("</system-reminder>");
        return builder.toString();
    }

    /**
     * 渲染单个技能的完整指令块。
     *
     * @param definition 技能定义
     * @return {@code <skill_content>} 文本
     */
    public String renderSkillContent(SkillDefinition definition) {
        StringBuilder builder = new StringBuilder();
        builder.append("<skill_content name=\"").append(escapeXml(definition.skill().getName())).append("\">\n")
                .append("<skill_resources>\n");
        List<AiSkillFile> files = definition.files();
        if (files == null || files.isEmpty()) {
            builder.append("This skill has no additional resource files.\n");
        } else {
            builder.append("Resources for this skill are managed by the platform. ")
                    .append("Read referenced files with the `skill_resource` tool using this skill name ")
                    .append("and a path from the list:\n");
            for (AiSkillFile file : files) {
                builder.append("- `").append(escapeXml(file.getPath())).append("` (")
                        .append(file.getSize()).append(" bytes)\n");
            }
        }
        builder.append("</skill_resources>\n\n")
                .append("<skill_instructions>\n")
                .append(definition.entryContent())
                .append("\n</skill_instructions>\n")
                .append("</skill_content>");
        return builder.toString();
    }

    /**
     * 归一化描述：去控制字符 → 折叠连续空白 → 去首尾 → 按码点截断。
     *
     * @param description 原始描述，可为 null
     * @return 归一化后的描述
     */
    public String normalizeDescription(String description) {
        if (description == null || description.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(description.length());
        boolean pendingSpace = false;
        for (int index = 0; index < description.length(); ) {
            int codePoint = description.codePointAt(index);
            index += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                pendingSpace = !builder.isEmpty();
                continue;
            }
            if (Character.isISOControl(codePoint)) {
                continue;
            }
            if (pendingSpace) {
                builder.append(' ');
                pendingSpace = false;
            }
            builder.appendCodePoint(codePoint);
        }
        return truncate(builder.toString(), properties.descriptionMaxLength());
    }

    /**
     * XML 转义：先处理 {@code &} 避免二次转义。
     *
     * @param value 原始文本
     * @return 转义后的文本
     */
    public String escapeXml(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
