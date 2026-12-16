package com.dayixia.server.config;

import com.dayixia.common.i18n.LocalizedText;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.module.SimpleModule;

/**
 * 本地化文本序列化配置：所有含 {@link LocalizedText} 字段的响应统一按当前请求语言解析。
 */
@Configuration(proxyBeanMethods = false)
public class LocalizedTextJacksonConfig {

    @Bean
    public JsonMapperBuilderCustomizer localizedTextJsonMapperCustomizer(MessageSource messageSource) {
        SimpleModule module = new SimpleModule("localized-text");
        module.addSerializer(LocalizedText.class, new LocalizedTextSerializer(messageSource));
        return builder -> builder.addModule(module);
    }
}
