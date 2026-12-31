package com.dayixia.server.chat.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.apache.commons.lang3.StringUtils;

import java.nio.charset.StandardCharsets;

/**
 * 发送消息请求体。
 *
 * @param content         消息正文
 * @param clientMessageId 可选幂等键
 */
public record SendMessageRequest(
        @NotBlank String content,
        @Size(max = 64) String clientMessageId) {

    /**
     * 用户消息正文去首尾空白后的 UTF-8 字节上限。
     */
    public static final int MAX_CONTENT_BYTES = 32 * 1024;

    /**
     * 校验正文去首尾空白后的 UTF-8 字节数，供 Bean Validation 的 {@link Max} 约束使用。
     *
     * @return 去空白后的 UTF-8 字节数
     */
    @JsonIgnore
    @Max(value = MAX_CONTENT_BYTES, message = "content must be at most 32768 UTF-8 bytes after trim")
    public int getContentUtf8Bytes() {
        return StringUtils.trimToEmpty(content).getBytes(StandardCharsets.UTF_8).length;
    }
}
