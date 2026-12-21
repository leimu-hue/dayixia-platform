package com.dayixia.common.i18n;

import com.dayixia.common.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 国际化消息解析统一入口测试。
 */
class MessageHelperTest {

    private MessageHelper helper;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        helper = new MessageHelper(messageSource);
    }

    @Test
    void resolvesErrorCodeByLocaleWithArgs() {
        assertThat(helper.getForLocale(ErrorCode.PARAM_INVALID, Locale.ENGLISH, "name"))
                .isEqualTo("Invalid request parameter: name");
        assertThat(helper.getForLocale(ErrorCode.PARAM_INVALID, Locale.SIMPLIFIED_CHINESE, "name"))
                .isEqualTo("参数校验失败：name");
    }

    @Test
    void resolvesMessageKeyWithArgs() {
        assertThat(helper.getForLocale(MessageKeys.SKILL_REPLAY_UNAVAILABLE, Locale.ENGLISH, "demo", 3))
                .contains("demo")
                .contains("v3");
        assertThat(helper.getForLocale(MessageKeys.SKILL_REPLAY_UNAVAILABLE, Locale.SIMPLIFIED_CHINESE, "demo", 3))
                .contains("demo")
                .contains("v3");
    }

    @Test
    void fallsBackToKeyWhenTranslationMissing() {
        assertThat(helper.getForLocale("missing.message.key", Locale.ENGLISH))
                .isEqualTo("missing.message.key");
        assertThat(helper.getForLocale("missing.message.key", Locale.ENGLISH, "arg"))
                .isEqualTo("missing.message.key");
    }

    @Test
    void fallsBackToExplicitFallbackWhenTranslationMissing() {
        assertThat(helper.getWithFallbackForLocale("missing.message.key", "Fallback", Locale.ENGLISH))
                .isEqualTo("Fallback");
    }

    @Test
    void resolvesLocalizedTextAndErrorCodeByRequestLocale() {
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        try {
            assertThat(helper.get(LocalizedText.of(MessageKeys.CHANNEL_TYPE_PLATFORM))).isEqualTo("平台");
            assertThat(helper.get(ErrorCode.LOGIN_FAILED)).isEqualTo("账号或密码错误");
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }
}
