package com.dayixia.common.i18n;

import com.dayixia.common.ErrorCode;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 国际化词条一致性测试：防止中英文词条缺失、占位符错位或代码引用不存在的 key。
 */
class MessagesBundleConsistencyTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[0-9]+}");

    private static Properties load(String resourceName) throws IOException {
        Properties properties = new Properties();
        InputStream stream = MessagesBundleConsistencyTest.class.getClassLoader().getResourceAsStream(resourceName);
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(stream, resourceName),
                StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private static List<String> placeholders(String message) {
        return PLACEHOLDER.matcher(message == null ? "" : message).results()
                .map(MatchResult::group)
                .toList();
    }

    @Test
    void defaultAndChineseBundlesHaveSameKeysAndPlaceholders() throws IOException {
        Properties en = load("messages.properties");
        Properties zh = load("messages_zh_CN.properties");

        assertThat(zh.keySet()).containsExactlyInAnyOrderElementsOf(en.keySet());
        for (String key : en.stringPropertyNames()) {
            assertThat(placeholders(zh.getProperty(key)))
                    .as("占位符不一致 key=%s", key)
                    .containsExactlyInAnyOrderElementsOf(placeholders(en.getProperty(key)));
        }
    }

    @Test
    void everyErrorCodeHasBothTranslations() throws IOException {
        Properties en = load("messages.properties");
        Properties zh = load("messages_zh_CN.properties");

        for (ErrorCode code : ErrorCode.values()) {
            if (code == ErrorCode.SUCCESS) {
                continue;
            }
            assertThat(en.containsKey(code.name())).as("messages.properties 缺少 %s", code.name()).isTrue();
            assertThat(zh.containsKey(code.name())).as("messages_zh_CN.properties 缺少 %s", code.name()).isTrue();
        }
    }

    @Test
    void everyDeclaredMessageKeyExistsInBothBundles() throws Exception {
        Properties en = load("messages.properties");
        Properties zh = load("messages_zh_CN.properties");

        for (Field field : MessageKeys.class.getDeclaredFields()) {
            int modifiers = field.getModifiers();
            if (!Modifier.isPublic(modifiers) || !Modifier.isStatic(modifiers)
                    || field.getType() != String.class) {
                continue;
            }
            String key = (String) field.get(null);
            assertThat(en.containsKey(key)).as("messages.properties 缺少 %s", key).isTrue();
            assertThat(zh.containsKey(key)).as("messages_zh_CN.properties 缺少 %s", key).isTrue();
        }
    }
}
