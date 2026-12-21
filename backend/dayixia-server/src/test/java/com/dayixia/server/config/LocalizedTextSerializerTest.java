package com.dayixia.server.config;

import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.common.i18n.LocalizedText;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 本地化文本序列化测试：响应输出按当前请求语言解析消息键，缺词条时回落消息键。
 */
class LocalizedTextSerializerTest {

    private JsonMapper createMapper() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        JsonMapper.Builder builder = JsonMapper.builder();
        new LocalizedTextJacksonConfig()
                .localizedTextJsonMapperCustomizer(new MessageHelper(messageSource)).customize(builder);
        return builder.build();
    }

    @Test
    void serializesLocalizedTextByCurrentRequestLocale() {
        JsonMapper mapper = createMapper();
        ChannelTypeDescriptor descriptor = new ChannelTypeDescriptor(
                "PLATFORM", LocalizedText.of(MessageKeys.CHANNEL_TYPE_PLATFORM),
                true, false, false, "^platform-default$", List.of());

        try {
            LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            assertThat(mapper.writeValueAsString(descriptor)).contains("\"displayName\":\"平台\"");

            LocaleContextHolder.setLocale(Locale.ENGLISH);
            assertThat(mapper.writeValueAsString(descriptor)).contains("\"displayName\":\"Platform\"");
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void fallsBackToMessageKeyWhenTranslationMissing() {
        JsonMapper mapper = createMapper();
        try {
            LocaleContextHolder.setLocale(Locale.ENGLISH);
            assertThat(mapper.writeValueAsString(LocalizedText.of("missing.message.key")))
                    .isEqualTo("\"missing.message.key\"");
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }
}
