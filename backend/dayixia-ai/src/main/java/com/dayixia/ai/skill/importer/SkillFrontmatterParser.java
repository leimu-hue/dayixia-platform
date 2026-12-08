package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillDocument;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * {@code SKILL.md} frontmatter 解析与校验。
 *
 * <p>只识别文件开头的 {@code ---} 块；YAML 走 SafeConstructor 并限制码点总量，
 * 不实例化任意类。DSH 的 {@code disable-model-invocation} / {@code user-invocable} 接受但忽略，
 * 未识别键一律忽略以保持向前兼容。
 */
@Component
@RequiredArgsConstructor
public class SkillFrontmatterParser {

    /**
     * 技能名称格式：小写 kebab-case。
     */
    private static final Pattern NAME_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    /**
     * 名称长度上限。
     */
    private static final int NAME_MAX_LENGTH = 64;
    /**
     * 描述长度上限。
     */
    private static final int DESCRIPTION_MAX_LENGTH = 1024;
    /**
     * 使用提示长度上限。
     */
    private static final int WHEN_TO_USE_MAX_LENGTH = 2048;
    /**
     * YAML 码点上限，防别名炸弹。
     */
    private static final int YAML_CODE_POINT_LIMIT = 1_000_000;
    /**
     * BOM 字符。
     */
    private static final char BOM = '\uFEFF';

    private final SkillImportProperties properties;
    private final SkillMetadataCodec metadataCodec;

    private static String stripBom(String text) {
        return !text.isEmpty() && text.charAt(0) == BOM ? text.substring(1) : text;
    }

    private static int indexOfLineBreak(String text, int from) {
        for (int index = from; index < text.length(); index++) {
            char current = text.charAt(index);
            if (current == '\n' || current == '\r') {
                return index;
            }
        }
        return -1;
    }

    private static BusinessException invalid(String detail) {
        return new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, detail);
    }

    /**
     * 解析技能 Markdown 的 frontmatter 与正文。
     *
     * @param markdown 文件全文
     * @return frontmatter 与正文
     * @throws BusinessException frontmatter 缺失、YAML 非法、字段类型或取值不合法、正文为空或超限
     */
    public SkillDocument parse(String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            throw invalid("frontmatter");
        }
        String text = stripBom(markdown);
        int firstLineEnd = indexOfLineBreak(text, 0);
        String firstLine = firstLineEnd < 0 ? text : text.substring(0, firstLineEnd);
        if (!"---".equals(firstLine.trim())) {
            throw invalid("frontmatter");
        }
        int yamlStart = firstLineEnd + 1;
        int closingLineStart = -1;
        int closingLineEnd = -1;
        int cursor = yamlStart;
        while (cursor <= text.length()) {
            int lineEnd = indexOfLineBreak(text, cursor);
            String line = lineEnd < 0 ? text.substring(cursor) : text.substring(cursor, lineEnd);
            if ("---".equals(line.trim())) {
                closingLineStart = cursor;
                closingLineEnd = lineEnd;
                break;
            }
            if (lineEnd < 0) {
                break;
            }
            cursor = lineEnd + 1;
        }
        if (closingLineStart < 0) {
            throw invalid("frontmatter");
        }
        String yamlBlock = text.substring(yamlStart, closingLineStart);
        String content = (closingLineEnd < 0 ? "" : text.substring(closingLineEnd + 1)).strip();
        if (content.isEmpty()) {
            throw invalid("content");
        }
        if (content.getBytes(StandardCharsets.UTF_8).length > properties.maxContentSize().toBytes()) {
            throw invalid("content");
        }
        return new SkillDocument(parseFrontmatter(yamlBlock), content);
    }

    private SkillFrontmatter parseFrontmatter(String yamlBlock) {
        Map<String, Object> fields = loadYaml(yamlBlock);
        String name = requiredString(fields, "name", NAME_MAX_LENGTH);
        if (!NAME_PATTERN.matcher(name).matches()) {
            throw invalid("name");
        }
        String description = requiredString(fields, "description", DESCRIPTION_MAX_LENGTH);
        String whenToUse = optionalString(fields, "whenToUse", WHEN_TO_USE_MAX_LENGTH);
        return new SkillFrontmatter(name, description, whenToUse, normalizeMetadata(fields.get("metadata")));
    }

    private Map<String, Object> loadYaml(String yamlBlock) {
        if (yamlBlock.isBlank()) {
            throw invalid("frontmatter");
        }
        LoaderOptions options = new LoaderOptions();
        options.setCodePointLimit(YAML_CODE_POINT_LIMIT);
        options.setAllowDuplicateKeys(false);
        Object loaded;
        try {
            loaded = new Yaml(new SafeConstructor(options)).load(yamlBlock);
        } catch (YAMLException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "frontmatter");
        }
        if (loaded == null) {
            throw invalid("frontmatter");
        }
        if (!(loaded instanceof Map<?, ?> raw)) {
            throw invalid("frontmatter");
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw invalid("frontmatter");
            }
            fields.put(key, entry.getValue());
        }
        return fields;
    }

    private String requiredString(Map<String, Object> fields, String field, int maxLength) {
        Object value = fields.get(field);
        if (!(value instanceof String text)) {
            throw invalid(field);
        }
        String trimmed = text.strip();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw invalid(field);
        }
        return trimmed;
    }

    private String optionalString(Map<String, Object> fields, String field, int maxLength) {
        Object value = fields.get(field);
        if (value == null) {
            return "";
        }
        if (!(value instanceof String text)) {
            throw invalid(field);
        }
        String trimmed = text.strip();
        if (trimmed.length() > maxLength) {
            throw invalid(field);
        }
        return trimmed;
    }

    private String normalizeMetadata(Object value) {
        if (value == null) {
            return "{}";
        }
        if (!(value instanceof Map<?, ?> raw)) {
            throw invalid("metadata");
        }
        Map<String, Object> metadata = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw invalid("metadata");
            }
            metadata.put(key, entry.getValue());
        }
        return metadataCodec.normalize(metadata);
    }
}
