package com.dayixia.ai.channel.support;

import com.dayixia.ai.channel.api.model.ChannelCredentialField;
import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * 渠道凭证编解码：字段校验、整体替换与规范化序列化。
 *
 * <p>不负责加解密；不提供任何形式的凭证回显。任何不合法输入都直接拒绝，
 * 不做静默丢弃或截断。
 */
@Component
@RequiredArgsConstructor
public class ChannelCredentialCodec {

    private static final int MAX_FIELDS = 16;
    private static final int DEFAULT_MAX_VALUE_LENGTH = 2048;
    private static final int MAX_JSON_BYTES = 8 * 1024;
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_.-]{0,63}$");

    private final ObjectMapper objectMapper;

    /**
     * 校验并规范化凭证。
     *
     * @param credential 凭证键值，可为 null
     * @param descriptor 渠道类型描述符
     * @return 按键名升序的紧凑 JSON；不配置凭证返回空串
     * @throws BusinessException 凭证不合法
     */
    public String normalize(Map<String, String> credential, ChannelTypeDescriptor descriptor) {
        if (descriptor == null) {
            throw invalid();
        }
        if (credential == null || credential.isEmpty()) {
            if (descriptor.credentialRequired()) {
                throw invalid();
            }
            return "";
        }
        if (credential.size() > MAX_FIELDS) {
            throw invalid();
        }
        Map<String, ChannelCredentialField> declaredFields = declaredFields(descriptor);
        if (!declaredFields.isEmpty()) {
            for (String key : credential.keySet()) {
                if (!declaredFields.containsKey(key)) {
                    throw invalid();
                }
            }
        }
        for (ChannelCredentialField field : descriptor.credentialFields()) {
            String value = credential.get(field.key());
            if (field.required() && (value == null || value.isBlank())) {
                throw invalid();
            }
        }
        for (Map.Entry<String, String> entry : credential.entrySet()) {
            String key = entry.getKey();
            if (key == null || !KEY_PATTERN.matcher(key).matches()) {
                throw invalid();
            }
            String value = entry.getValue();
            if (value == null || value.isBlank()) {
                throw invalid();
            }
            ChannelCredentialField field = declaredFields.get(key);
            int maxLength = field == null || field.maxLength() <= 0
                    ? DEFAULT_MAX_VALUE_LENGTH : field.maxLength();
            if (value.length() > maxLength) {
                throw invalid();
            }
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(new TreeMap<>(credential));
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.CHANNEL_CREDENTIAL_INVALID, e);
        }
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_JSON_BYTES) {
            throw invalid();
        }
        return json;
    }

    private Map<String, ChannelCredentialField> declaredFields(ChannelTypeDescriptor descriptor) {
        Map<String, ChannelCredentialField> fields = new HashMap<>();
        for (ChannelCredentialField field : descriptor.credentialFields()) {
            fields.put(field.key(), field);
        }
        return fields;
    }

    private BusinessException invalid() {
        return new BusinessException(ErrorCode.CHANNEL_CREDENTIAL_INVALID);
    }
}
