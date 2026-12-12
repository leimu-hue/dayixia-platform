package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.api.model.SkillImportWarningVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

/**
 * 批次扫描警告编解码（{@code ai_skill_import_batch.warnings}）。
 *
 * <p>警告只用于展示解析提示，编码失败不阻断准备链路，解码失败按空清单处理，脏数据不拖垮查询。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillWarningCodec {

    /**
     * 警告清单 JSON 类型。
     */
    private static final TypeReference<List<SkillImportWarningVO>> LIST_TYPE = new TypeReference<>() {
    };
    /**
     * 空清单 JSON。
     */
    private static final String EMPTY = "[]";

    private final ObjectMapper objectMapper;

    /**
     * 序列化警告清单。
     *
     * @param warnings 警告清单，可为 null
     * @return JSON 数组文本；空清单返回 {@code []}
     */
    public String encode(List<SkillImportWarningVO> warnings) {
        if (warnings == null || warnings.isEmpty()) {
            return EMPTY;
        }
        try {
            return objectMapper.writeValueAsString(warnings);
        } catch (JacksonException e) {
            log.warn("Failed to encode skill batch warnings count={}", warnings.size(), e);
            return EMPTY;
        }
    }

    /**
     * 解析库内警告清单。
     *
     * @param json JSON 数组文本，可为空
     * @return 警告清单；空白或解析失败返回空清单
     */
    public List<SkillImportWarningVO> decode(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<SkillImportWarningVO> parsed = objectMapper.readValue(json, LIST_TYPE);
            return parsed == null ? List.of() : List.copyOf(parsed);
        } catch (JacksonException e) {
            log.warn("Failed to decode skill batch warnings length={}", json.length());
            return List.of();
        }
    }
}
