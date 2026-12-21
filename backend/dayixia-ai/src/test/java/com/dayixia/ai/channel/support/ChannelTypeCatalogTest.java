package com.dayixia.ai.channel.support;

import com.dayixia.ai.channel.api.model.ChannelCredentialField;
import com.dayixia.ai.channel.api.model.ChannelTypeDescriptor;
import com.dayixia.common.i18n.LocalizedText;
import com.dayixia.common.i18n.MessageKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 渠道类型目录测试（对应测试计划 2.1）。
 */
class ChannelTypeCatalogTest {

    private final ChannelTypeCatalog catalog = new ChannelTypeCatalog();

    @Test
    void listKeepsRegistrationOrder() {
        assertThat(catalog.list())
                .extracting(ChannelTypeDescriptor::type)
                .containsExactly("PLATFORM", "QQ");
    }

    @Test
    void findNormalizesCaseAndWhitespace() {
        assertThat(catalog.find(" qq ")).get()
                .extracting(ChannelTypeDescriptor::type)
                .isEqualTo("QQ");
    }

    @Test
    void displayNamesUseMessageKeys() {
        assertThat(catalog.list())
                .extracting(ChannelTypeDescriptor::displayName)
                .containsExactly(LocalizedText.of(MessageKeys.CHANNEL_TYPE_PLATFORM),
                        LocalizedText.of(MessageKeys.CHANNEL_TYPE_QQ));
    }

    @Test
    void findUnknownReturnsEmpty() {
        assertThat(catalog.find("WECHAT")).isEmpty();
        assertThat(catalog.find("  ")).isEmpty();
        assertThat(catalog.find(null)).isEmpty();
    }

    @Test
    void platformDescriptorIsReadOnly() {
        ChannelTypeDescriptor descriptor = catalog.find("PLATFORM").orElseThrow();

        assertThat(descriptor.builtIn()).isTrue();
        assertThat(descriptor.manageable()).isFalse();
        assertThat(descriptor.credentialRequired()).isFalse();
        assertThat(descriptor.credentialFields()).isEmpty();
        assertThat(descriptor.accountKeyPattern()).isEqualTo("^platform-default$");
    }

    @Test
    void qqDescriptorDeclaresCredentialFields() {
        ChannelTypeDescriptor descriptor = catalog.find("QQ").orElseThrow();

        assertThat(descriptor.builtIn()).isFalse();
        assertThat(descriptor.manageable()).isTrue();
        assertThat(descriptor.credentialRequired()).isTrue();
        assertThat(descriptor.credentialFields())
                .extracting(ChannelCredentialField::key)
                .containsExactly("appId", "appSecret", "token");
    }
}
