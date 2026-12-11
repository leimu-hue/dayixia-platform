package com.dayixia.ai.channel.impl;

import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.mapper.AiChannelAccountMapper;
import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.support.ChannelTypeCatalog;
import com.dayixia.common.enums.EnabledStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 渠道账号运行契约测试（对应测试计划 2.7）。
 */
@ExtendWith(MockitoExtension.class)
class ChannelAccountCatalogServiceTest {

    @Mock
    private AiChannelAccountMapper accountMapper;

    private ChannelAccountCatalogService service;

    @BeforeEach
    void setUp() {
        service = new ChannelAccountCatalogService(accountMapper, new ChannelTypeCatalog());
    }

    @Test
    void checkAvailableByIdReturnsStatus() {
        when(accountMapper.selectActiveById(2L))
                .thenReturn(account(2L, "QQ", "bot-1", EnabledStatus.ENABLED));

        ChannelAccountAvailability availability = service.checkAvailable(2L);

        assertThat(availability).isNotNull();
        assertThat(availability.available()).isTrue();
        assertThat(availability.status()).isEqualTo(1);
        assertThat(availability.accountKey()).isEqualTo("bot-1");
    }

    @Test
    void checkAvailableByTypeNormalizesInput() {
        when(accountMapper.selectActiveByTypeAndKey(ChannelType.QQ, "bot-1"))
                .thenReturn(account(2L, "QQ", "bot-1", EnabledStatus.DISABLED));

        ChannelAccountAvailability availability = service.checkAvailable(" qq ", " bot-1 ");

        assertThat(availability).isNotNull();
        assertThat(availability.available()).isFalse();
    }

    @Test
    void checkAvailableReturnsNullWhenMissing() {
        when(accountMapper.selectActiveById(9L)).thenReturn(null);

        assertThat(service.checkAvailable(9L)).isNull();
        assertThat(service.checkAvailable(null)).isNull();
        assertThat(service.checkAvailable(" ", "bot-1")).isNull();
    }

    @Test
    void lockForReferenceDelegatesToMapper() {
        service.lockForReference(2L);

        verify(accountMapper).lockById(2L);
    }

    private AiChannelAccount account(Long id, String type, String key, EnabledStatus status) {
        AiChannelAccount account = new AiChannelAccount();
        account.setId(id);
        account.setChannelType(ChannelType.ofCode(type));
        account.setAccountKey(key);
        account.setDisplayName(key);
        account.setStatus(status);
        return account;
    }
}
