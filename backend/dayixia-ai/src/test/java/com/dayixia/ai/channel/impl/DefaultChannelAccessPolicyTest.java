package com.dayixia.ai.channel.impl;

import com.dayixia.ai.channel.api.enums.ChannelType;
import com.dayixia.ai.channel.api.model.ChannelAccessIdentity;
import com.dayixia.ai.channel.api.model.ChannelAccessibleAccount;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.channel.entity.AiChannelAccount;
import com.dayixia.ai.channel.mapper.AiChannelAccountMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 内置身份渠道策略测试：身份过滤、默认标记、排序与拒绝路径。
 */
@ExtendWith(MockitoExtension.class)
class DefaultChannelAccessPolicyTest {

    @Mock
    private AiChannelAccountMapper accountMapper;

    private DefaultChannelAccessPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new DefaultChannelAccessPolicy(accountMapper);
    }

    @Test
    void regularUserOnlyGetsPlatformAccountAsDefault() {
        when(accountMapper.selectEnabledAccessSummaries()).thenReturn(List.of(
                account(1L, ChannelType.PLATFORM, "platform-default", EnabledStatus.ENABLED),
                account(2L, ChannelType.QQ, "bot-1", EnabledStatus.ENABLED)));

        List<ChannelAccessibleAccount> result = policy.listAccessible(identity("user"));

        assertThat(result).containsExactly(
                new ChannelAccessibleAccount(1L, "PLATFORM", "platform-default", "展示名", true));
    }

    @Test
    void adminGetsAllEnabledAccountsInMapperOrderWithPlatformDefault() {
        when(accountMapper.selectEnabledAccessSummaries()).thenReturn(List.of(
                account(1L, ChannelType.PLATFORM, "platform-default", EnabledStatus.ENABLED),
                account(3L, ChannelType.QQ, "bot-2", EnabledStatus.ENABLED),
                account(2L, ChannelType.QQ, "bot-1", EnabledStatus.ENABLED)));

        List<ChannelAccessibleAccount> result = policy.listAccessible(identity("admin"));

        assertThat(result).extracting(ChannelAccessibleAccount::id).containsExactly(1L, 3L, 2L);
        assertThat(result).extracting(ChannelAccessibleAccount::isDefault).containsExactly(true, false, false);
    }

    @Test
    void roleSetContainingAdminAndUserUsesAdminRule() {
        when(accountMapper.selectEnabledAccessSummaries()).thenReturn(List.of(
                account(2L, ChannelType.QQ, "bot-1", EnabledStatus.ENABLED)));

        List<ChannelAccessibleAccount> result = policy.listAccessible(
                new ChannelAccessIdentity(7L, Set.of("user", "admin")));

        assertThat(result).extracting(ChannelAccessibleAccount::id).containsExactly(2L);
    }

    @Test
    void roleCodeComparisonIsCaseSensitiveAndEmptyRolesActAsRegularUser() {
        when(accountMapper.selectEnabledAccessSummaries()).thenReturn(List.of(
                account(1L, ChannelType.PLATFORM, "platform-default", EnabledStatus.ENABLED),
                account(2L, ChannelType.QQ, "bot-1", EnabledStatus.ENABLED)));

        assertThat(policy.listAccessible(new ChannelAccessIdentity(7L, Set.of("ADMIN"))))
                .extracting(ChannelAccessibleAccount::id).containsExactly(1L);
        assertThat(policy.listAccessible(new ChannelAccessIdentity(7L, Set.of())))
                .extracting(ChannelAccessibleAccount::id).containsExactly(1L);
    }

    @Test
    void regularUserCanUsePlatformChannel() {
        when(accountMapper.selectActiveById(1L))
                .thenReturn(account(1L, ChannelType.PLATFORM, "platform-default", EnabledStatus.ENABLED));

        ChannelAccountAvailability availability = policy.requireAccessible(identity("user"), 1L);

        assertThat(availability.id()).isEqualTo(1L);
        assertThat(availability.available()).isTrue();
        assertThat(availability.status()).isEqualTo(EnabledStatus.ENABLED.code());
    }

    @Test
    void adminCanUseEnabledQqChannel() {
        when(accountMapper.selectActiveById(2L))
                .thenReturn(account(2L, ChannelType.QQ, "bot-1", EnabledStatus.ENABLED));

        ChannelAccountAvailability availability = policy.requireAccessible(identity("admin"), 2L);

        assertThat(availability.id()).isEqualTo(2L);
        assertThat(availability.channelType()).isEqualTo("QQ");
    }

    @Test
    void nullIdentityIsRejectedWithoutQueryingMapper() {
        assertThatThrownBy(() -> policy.listAccessible(null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
        assertThatThrownBy(() -> policy.requireAccessible(new ChannelAccessIdentity(0L, Set.of("admin")), 1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN));
        verifyNoInteractions(accountMapper);
    }

    @Test
    void invalidChannelIdIsRejected() {
        for (Long invalid : new Long[]{null, 0L, -1L}) {
            assertThatThrownBy(() -> policy.requireAccessible(identity("admin"), invalid))
                    .isInstanceOfSatisfying(BusinessException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                        assertThat(e.getArgs()).containsExactly("channelAccountId");
                    });
        }
        verifyNoInteractions(accountMapper);
    }

    @Test
    void missingChannelIsRejected() {
        when(accountMapper.selectActiveById(99L)).thenReturn(null);

        assertThatThrownBy(() -> policy.requireAccessible(identity("admin"), 99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND));
    }

    @Test
    void disabledChannelIsRejectedForUserAndAdmin() {
        when(accountMapper.selectActiveById(1L))
                .thenReturn(account(1L, ChannelType.PLATFORM, "platform-default", EnabledStatus.DISABLED));

        assertThatThrownBy(() -> policy.requireAccessible(identity("user"), 1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
        assertThatThrownBy(() -> policy.requireAccessible(identity("admin"), 1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
    }

    @Test
    void regularUserCannotUseQqChannel() {
        when(accountMapper.selectActiveById(2L))
                .thenReturn(account(2L, ChannelType.QQ, "bot-1", EnabledStatus.ENABLED));

        assertThatThrownBy(() -> policy.requireAccessible(identity("user"), 2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
    }

    private ChannelAccessIdentity identity(String role) {
        return new ChannelAccessIdentity(7L, Set.of(role));
    }

    private AiChannelAccount account(Long id, ChannelType type, String key, EnabledStatus status) {
        AiChannelAccount account = new AiChannelAccount();
        account.setId(id);
        account.setChannelType(type);
        account.setAccountKey(key);
        account.setDisplayName("展示名");
        account.setStatus(status);
        account.setSort(0);
        return account;
    }
}
