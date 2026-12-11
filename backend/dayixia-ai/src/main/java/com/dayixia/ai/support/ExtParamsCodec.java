package com.dayixia.ai.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 扩展参数编解码：形状校验、大小限制、键名校验、序列化与解析。
 *
 * <p>各领域共用同一套形状规则，差异只在保留键集合与是否拒绝敏感键；
 * 任何不合法输入都直接拒绝，不做静默丢弃或截断。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExtParamsCodec {

    private static final int MAX_KEYS = 32;
    private static final int MAX_LENGTH = 4096;
    private static final int MAX_DEPTH = 3;
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_.-]{0,63}$");
    private static final List<String> SENSITIVE_KEY_PARTS = List.of("key", "token", "secret", "password");
    private static final Set<String> AI_CHANNEL_RESERVED_KEYS =
            Set.of("baseurl", "apikey", "protocol", "name");
    private static final Set<String> AI_MODEL_RESERVED_KEYS = Set.of(
            "model", "modelkey", "temperature", "maxtokens", "messages", "stream");
    private static final Set<String> CHANNEL_ACCOUNT_RESERVED_KEYS = Set.of(
            "channeltype", "accountkey", "displayname", "credential", "status", "sort");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    /**
     * 校验并序列化模型配置的接入通道扩展参数。
     *
     * @param params 扩展参数，可为 null
     * @return 紧凑 JSON 字符串；null 返回 {}
     * @throws BusinessException 参数不合法
     */
    public String normalizeForChannel(Map<String, Object> params) {
        return normalize(params, AI_CHANNEL_RESERVED_KEYS);
    }

    /**
     * 校验并序列化模型配置的模型扩展参数。
     *
     * @param params 扩展参数，可为 null
     * @return 紧凑 JSON 字符串；null 返回 {}
     * @throws BusinessException 参数不合法
     */
    public String normalizeForModel(Map<String, Object> params) {
        return normalize(params, AI_MODEL_RESERVED_KEYS);
    }

    /**
     * 校验并序列化渠道账号扩展参数。
     *
     * @param params 扩展参数，可为 null
     * @return 紧凑 JSON 字符串；null 返回 {}
     * @throws BusinessException 参数不合法
     */
    public String normalizeForChannelAccount(Map<String, Object> params) {
        return normalize(params, CHANNEL_ACCOUNT_RESERVED_KEYS);
    }

    /**
     * 按调用方给定的保留键校验并序列化扩展参数，供新领域直接复用。
     *
     * @param params       扩展参数，可为 null
     * @param reservedKeys 该领域不允许使用的键名（小写）
     * @return 紧凑 JSON 字符串；null 返回 {}
     * @throws BusinessException 参数不合法
     */
    public String normalize(Map<String, Object> params, Set<String> reservedKeys) {
        return normalize(params, reservedKeys, true, "extParams");
    }

    /**
     * 校验并序列化技能 frontmatter 元数据。
     *
     * <p>形状规则（键名正则、键数、嵌套深度、长度）与扩展参数一致，但不做保留键与敏感键校验：
     * 元数据允许出现 {@code author}、{@code license} 这类键，也不参与调用参数拼装。
     *
     * @param metadata 元数据，可为 null
     * @return 紧凑 JSON 字符串；null 返回 {}
     * @throws BusinessException 形状不合法
     */
    public String normalizeForSkillMetadata(Map<String, Object> metadata) {
        return normalize(metadata, Set.of(), false, "metadata");
    }

    /**
     * 解析库内扩展参数。
     *
     * <p>空白、非对象或解析失败一律返回空对象，脏数据不拖垮列表查询。
     *
     * @param json 库内 JSON 文本
     * @return 不可变参数对象；无配置或解析失败返回空对象
     */
    public Map<String, Object> decode(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(json, MAP_TYPE);
            if (parsed == null) {
                return Map.of();
            }
            return Collections.unmodifiableMap(new LinkedHashMap<>(parsed));
        } catch (JacksonException e) {
            log.warn("Failed to decode ext params length={}", json.length());
            return Map.of();
        }
    }

    private String normalize(Map<String, Object> params, Set<String> reservedKeys, boolean rejectSensitiveKeys,
                             String field) {
        if (params == null) {
            return "{}";
        }
        if (params.size() > MAX_KEYS) {
            throw invalid(field);
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            validateKey(entry.getKey(), reservedKeys, rejectSensitiveKeys, field);
            validateValue(entry.getValue(), 1, reservedKeys, rejectSensitiveKeys, field);
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(params);
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, e, field);
        }
        if (json.length() > MAX_LENGTH) {
            throw invalid(field);
        }
        return json;
    }

    private void validateKey(String key, Set<String> reservedKeys, boolean rejectSensitiveKeys, String field) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw invalid(field);
        }
        String lower = key.toLowerCase(Locale.ROOT);
        if (rejectSensitiveKeys && SENSITIVE_KEY_PARTS.stream().anyMatch(lower::contains)) {
            throw invalid(field);
        }
        if (reservedKeys.contains(lower)) {
            throw invalid(field);
        }
    }

    private void validateValue(Object value, int depth, Set<String> reservedKeys, boolean rejectSensitiveKeys,
                               String field) {
        if (depth > MAX_DEPTH || value == null) {
            throw invalid(field);
        }
        if (value instanceof String || value instanceof Boolean || value instanceof Number) {
            return;
        }
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String nestedKey)) {
                    throw invalid(field);
                }
                validateKey(nestedKey, reservedKeys, rejectSensitiveKeys, field);
                validateValue(entry.getValue(), depth + 1, reservedKeys, rejectSensitiveKeys, field);
            }
            return;
        }
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                validateValue(item, depth + 1, reservedKeys, rejectSensitiveKeys, field);
            }
            return;
        }
        throw invalid(field);
    }

    private BusinessException invalid(String field) {
        return new BusinessException(ErrorCode.PARAM_INVALID, field);
    }
}
