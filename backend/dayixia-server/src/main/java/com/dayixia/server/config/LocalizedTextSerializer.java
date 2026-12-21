package com.dayixia.server.config;

import com.dayixia.common.i18n.LocalizedText;
import com.dayixia.common.i18n.MessageHelper;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * 本地化文本序列化器：响应输出时按当前请求语言解析消息键，未命中词条时回落消息键。
 */
public class LocalizedTextSerializer extends ValueSerializer<LocalizedText> {

    private final MessageHelper messageHelper;

    public LocalizedTextSerializer(MessageHelper messageHelper) {
        this.messageHelper = messageHelper;
    }

    @Override
    public void serialize(LocalizedText value, JsonGenerator generator, SerializationContext context)
            throws JacksonException {
        generator.writeString(messageHelper.get(value));
    }
}
