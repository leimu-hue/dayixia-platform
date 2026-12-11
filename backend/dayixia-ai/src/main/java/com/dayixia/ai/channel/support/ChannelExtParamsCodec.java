package com.dayixia.ai.channel.support;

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
 * 渠道扩展参数编解码：形状校验、大小限制、保留键与敏感键校验。
 *
 * <p>规则与模型配置的扩展参数一致，但保留键按渠道账号字段定义；与模型配置领域解耦。
 * 任何不合法输入都直接拒绝，不做静默丢弃或截断。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChannelExtParamsCodec {

    private static final int MAX_KEYS = 32;
    private static final int MAX_LENGTH = 4096;
    private static final int MAX_DEPTH = 3;
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_.-]{0,63}$");
    private static final List<String> SENSITIVE_KEY_PARTS = List.of("key", "token", "secret", "password");
    private static final Set<String> RESERVED_KEYS = Set.of(
            "channeltype", "accountkey", "displayname", "credential", "status", "sort");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    /**
     * 校验并序列化扩展参数。
     *
     * @param params 扩展参数，可为 null
     * @return 紧凑 JSON 字符串；null 返回 {}
     * @throws BusinessException 参数不合法
     */
    public String normalize(Map<String, Object> params) {
        if (params == null) {
            return "{}";
        }
        if (params.size() > MAX_KEYS) {
            throw invalid();
        }
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            validateKey(entry.getKey());
            validateValue(entry.getValue(), 1);
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(params);
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, e, "extParams");
        }
        if (json.length() > MAX_LENGTH) {
            throw invalid();
        }
        return json;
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
            log.warn("Failed to decode channel ext params length={}", json.length());
            return Map.of();
        }
    }

    private void validateKey(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw invalid();
        }
        String lower = key.toLowerCase(Locale.ROOT);
        if (SENSITIVE_KEY_PARTS.stream().anyMatch(lower::contains)) {
            throw invalid();
        }
        if (RESERVED_KEYS.contains(lower)) {
            throw invalid();
        }
    }

    private void validateValue(Object value, int depth) {
        if (depth > MAX_DEPTH || value == null) {
            throw invalid();
        }
        if (value instanceof String || value instanceof Boolean || value instanceof Number) {
            return;
        }
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String nestedKey)) {
                    throw invalid();
                }
                validateKey(nestedKey);
                validateValue(entry.getValue(), depth + 1);
            }
            return;
        }
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                validateValue(item, depth + 1);
            }
            return;
        }
        throw invalid();
    }

    private BusinessException invalid() {
        return new BusinessException(ErrorCode.PARAM_INVALID, "extParams");
    }
}
